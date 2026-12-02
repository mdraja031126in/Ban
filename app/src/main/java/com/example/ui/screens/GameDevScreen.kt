package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.example.gamedev.*
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun GameDevScreen(
  viewModel: StudioViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val engine = remember { GameDevEngine() }
  val state = engine.state

  // Game loop ticker
  LaunchedEffect(state.playState) {
    if (state.playState == GamePlayState.PLAYING) {
      val startTime = System.currentTimeMillis()
      var lastT = startTime
      while (isActive && engine.state.playState == GamePlayState.PLAYING) {
        val now = System.currentTimeMillis()
        val dt = (now - lastT) / 1000f
        lastT = now
        engine.stepSimulation(dt)
        delay(16L)
      }
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = BlenderDarkBase,
    contentWindowInsets = WindowInsets.safeDrawing
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(BlenderDarkBase)
    ) {
      // Top Bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .background(BlenderHeader)
          .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = BlenderCardBg,
          border = BorderStroke(1.dp, BlenderBorder),
          modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onBack)
            .testTag("btn_gamedev_back")
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        }
        Icon(Icons.Default.SportsEsports, null, tint = BlenderOrange, modifier = Modifier.size(20.dp))
        Text("IN3D Game Studio", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)

        Row(
          modifier = Modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState()),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.End
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            GamePreset.entries.forEach { p ->
              val sel = state.preset == p
              Button(
                onClick = { engine.loadPreset(p) },
                colors = ButtonDefaults.buttonColors(containerColor = if (sel) BlenderOrange else BlenderCardBg),
                border = BorderStroke(1.dp, if (sel) BlenderOrangeLight else BlenderBorder),
                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
              ) { Text(p.label, fontSize = 10.sp, color = Color.White, maxLines = 1) }
            }

            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (state.debugMode) BlenderCyan else BlenderCardBg,
              border = BorderStroke(1.dp, if (state.debugMode) Color.White else BlenderBorder),
              modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { engine.toggleDebugMode() }
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                  Icons.Default.BugReport,
                  "Debug Logs",
                  tint = if (state.debugMode) Color.Black else TextPrimary,
                  modifier = Modifier.size(17.dp)
                )
              }
            }
          }
        }
      }

      // Main Adaptive Studio View
      BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val isWide = maxWidth >= 700.dp

        val scriptingPane: @Composable (Modifier) -> Unit = { paneMod ->
          Card(
            modifier = paneMod,
            colors = CardDefaults.cardColors(containerColor = BlenderPanelSurface),
            border = BorderStroke(1.dp, BlenderBorder),
            shape = RoundedCornerShape(0.dp)
          ) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Visual Node Scripting", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                  onClick = { engine.addVisualNode(NodeKind.ACTION, "Add Score", "ADD_SCORE", "15") },
                  colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
                  border = BorderStroke(1.dp, BlenderCyan.copy(alpha = 0.7f)),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  modifier = Modifier.height(30.dp)
                ) { Text("+ Score Node", fontSize = 10.sp, color = BlenderCyan, fontWeight = FontWeight.SemiBold) }

                Button(
                  onClick = { engine.addVisualNode(NodeKind.ACTION, "Player Boost", "BOOST_PLAYER", "5.0") },
                  colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
                  border = BorderStroke(1.dp, BlenderOrange.copy(alpha = 0.7f)),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  modifier = Modifier.height(30.dp)
                ) { Text("+ Boost Node", fontSize = 10.sp, color = BlenderOrange, fontWeight = FontWeight.SemiBold) }
              }

              LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                items(state.nodes, key = { it.id }) { node ->
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = BlenderCardBg,
                    border = BorderStroke(1.dp, BlenderBorder),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(node.title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Op: ${node.opCode} • Val: ${node.paramValue}", color = TextSecondary, fontSize = 10.sp)
                      }
                      IconButton(onClick = { engine.removeVisualNode(node.id) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, "Remove Node", tint = BlenderRed, modifier = Modifier.size(16.dp))
                      }
                    }
                  }
                }
              }

              HorizontalDivider(color = BlenderBorder)
              Text("Game Variables & Telemetry", color = BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
              ) {
                for ((k, v) in state.variables) {
                  Text("${k.uppercase()}: ${"%.1f".format(v)}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
              }
              Text("Collisions / Triggers: ${state.collisionCount}", color = BlenderCyan, fontSize = 11.sp)
            }
          }
        }

        val viewportPane: @Composable (Modifier) -> Unit = { vpMod ->
          Box(
            modifier = vpMod.background(Color(0xFF0F1117))
          ) {
            Column(
              modifier = Modifier.fillMaxSize().padding(16.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Icon(Icons.Default.SportsEsports, null, tint = BlenderOrange.copy(alpha = 0.7f), modifier = Modifier.size(56.dp))
              Spacer(Modifier.height(8.dp))
              Text(state.preset.label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
              Text(state.preset.description, color = TextSecondary, fontSize = 12.sp)
              Spacer(Modifier.height(12.dp))

              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { engine.startPlay() },
                  colors = ButtonDefaults.buttonColors(containerColor = BlenderGreen, contentColor = Color.White),
                  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                  modifier = Modifier.testTag("btn_game_play")
                ) {
                  Icon(Icons.Default.PlayArrow, null)
                  Spacer(Modifier.width(4.dp))
                  Text("Play", fontWeight = FontWeight.Bold)
                }

                Button(
                  onClick = { engine.pausePlay() },
                  colors = ButtonDefaults.buttonColors(containerColor = BlenderYellow, contentColor = Color.Black),
                  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                  Icon(Icons.Default.Pause, null)
                  Spacer(Modifier.width(4.dp))
                  Text("Pause", color = Color.Black, fontWeight = FontWeight.Bold)
                }

                Button(
                  onClick = { engine.stopAndReset() },
                  colors = ButtonDefaults.buttonColors(containerColor = BlenderRed, contentColor = Color.White),
                  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                  Icon(Icons.Default.Stop, null)
                  Spacer(Modifier.width(4.dp))
                  Text("Stop", fontWeight = FontWeight.Bold)
                }
              }
            }

            if (state.playState == GamePlayState.PLAYING) {
              Box(modifier = Modifier.fillMaxSize()) {
                Row(
                  modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  FilledIconButton(
                    onClick = { engine.triggerAction() },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = BlenderBlue),
                    modifier = Modifier.size(52.dp)
                  ) {
                    Icon(Icons.Default.FlashOn, "Action", tint = Color.White)
                  }
                  FilledIconButton(
                    onClick = { engine.triggerJump() },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = BlenderOrange),
                    modifier = Modifier.size(58.dp)
                  ) {
                    Icon(Icons.Default.ArrowUpward, "Jump", tint = Color.White)
                  }
                }

                if (state.debugMode) {
                  Surface(
                    color = Color.Black.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, BlenderCyan.copy(alpha = 0.6f)),
                    modifier = Modifier
                      .align(Alignment.TopEnd)
                      .padding(10.dp)
                      .width(220.dp)
                  ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text("Debug Log", color = BlenderCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                      state.debugLogs.take(5).forEach { log ->
                        Text("• $log", color = Color.White, fontSize = 9.sp, maxLines = 1)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        if (isWide) {
          Row(modifier = Modifier.fillMaxSize()) {
            scriptingPane(Modifier.width(310.dp).fillMaxHeight())
            viewportPane(Modifier.weight(1f).fillMaxHeight())
          }
        } else {
          Column(modifier = Modifier.fillMaxSize()) {
            viewportPane(Modifier.weight(1f).fillMaxWidth())
            scriptingPane(Modifier.fillMaxWidth().height(250.dp))
          }
        }
      }
    }
  }
}
