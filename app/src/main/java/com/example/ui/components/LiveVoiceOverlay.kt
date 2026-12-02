package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.LiveToolExecutionLog
import com.example.ai.LiveTranscriptItem
import com.example.ai.LiveVoiceStatus
import com.example.ui.theme.LocalStudioPalette

@Composable
fun LiveVoiceOverlay(
  status: LiveVoiceStatus,
  activeToolName: String?,
  errorMessage: String?,
  transcripts: List<LiveTranscriptItem>,
  toolLogs: List<LiveToolExecutionLog>,
  onToggleLiveVoice: () -> Unit,
  onSendText: (String) -> Unit,
  onClearLogs: () -> Unit,
  onClosePanel: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  var isExpanded by remember { mutableStateOf(true) }
  var quickText by remember { mutableStateOf("") }
  val isLiveActive = status == LiveVoiceStatus.CONNECTING ||
    status == LiveVoiceStatus.LISTENING ||
    status == LiveVoiceStatus.SPEAKING ||
    status == LiveVoiceStatus.EXECUTING_TOOL

  val statusDotColor = when (status) {
    LiveVoiceStatus.LISTENING -> palette.positive
    LiveVoiceStatus.SPEAKING -> palette.accent
    LiveVoiceStatus.EXECUTING_TOOL -> palette.warning
    LiveVoiceStatus.CONNECTING -> palette.secondaryAccent
    LiveVoiceStatus.ERROR -> palette.danger
    LiveVoiceStatus.IDLE -> palette.textMuted
  }

  val transcriptScrollState = rememberLazyListState()
  LaunchedEffect(transcripts.size) {
    if (transcripts.isNotEmpty()) {
      transcriptScrollState.animateScrollToItem(transcripts.lastIndex)
    }
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.panelSurface.copy(alpha = 0.96f),
    border = BorderStroke(1.2.dp, if (isLiveActive) palette.accent else palette.borderBright),
    shadowElevation = 8.dp,
    modifier = modifier
      .widthIn(min = 240.dp, max = 356.dp)
      .testTag("live_voice_panel")
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Box(
          modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(statusDotColor)
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.live_voice_panel_title),
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = buildString {
              append(status.label)
              if (!activeToolName.isNullOrBlank()) {
                append(" • Tool: $activeToolName")
              }
            },
            color = if (status == LiveVoiceStatus.ERROR) palette.danger else palette.textSecondary,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("live_voice_status_text")
          )
        }

        StudioCompactButton(
          label = if (isLiveActive) "Stop" else "Start",
          icon = if (isLiveActive) Icons.Default.Stop else Icons.Default.Mic,
          onClick = onToggleLiveVoice,
          containerColor = if (isLiveActive) palette.danger else palette.accent,
          contentColor = palette.textOnAccent,
          testTag = "btn_live_voice_panel_toggle"
        )

        IconButton(
          onClick = { isExpanded = !isExpanded },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .testTag("btn_live_voice_expand")
        ) {
          Icon(
            imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
            contentDescription = if (isExpanded) "Collapse Live Voice panel" else "Expand Live Voice panel",
            tint = palette.textPrimary,
            modifier = Modifier.size(18.dp)
          )
        }

        StudioPanelCloseButton(
          onClick = onClosePanel,
          contentDescription = "Hide Live Voice panel",
          size = 32.dp,
          testTag = "btn_live_voice_close"
        )
      }

      AnimatedVisibility(visible = isExpanded) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (!errorMessage.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = palette.danger.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.6f))
            ) {
              Text(
                text = errorMessage,
                color = palette.danger,
                fontSize = 11.sp,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 8.dp, vertical = 6.dp)
                  .testTag("live_voice_error_text")
              )
            }
          }

          // Live Transcripts Section
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.border)
          ) {
            Column(modifier = Modifier.padding(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text(
                  text = "LIVE TRANSCRIPT",
                  color = palette.textSecondary,
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold
                )
                if (transcripts.isNotEmpty() || toolLogs.isNotEmpty()) {
                  Text(
                    text = stringResource(R.string.live_voice_clear_logs),
                    color = palette.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                      .clip(RoundedCornerShape(4.dp))
                      .clickable(onClick = onClearLogs)
                      .padding(horizontal = 6.dp, vertical = 2.dp)
                      .testTag("btn_live_voice_clear")
                  )
                }
              }
              Spacer(Modifier.height(4.dp))
              if (transcripts.isEmpty()) {
                Text(
                  text = "Tap Start and say: \"Create a white cube\", \"Select pencil\", or \"Make its color blue\".",
                  color = palette.textMuted,
                  fontSize = 10.5.sp
                )
              } else {
                LazyColumn(
                  state = transcriptScrollState,
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 104.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  items(transcripts, key = { it.id }) { item ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                      Text(
                        text = "${item.speaker}:",
                        color = when (item.speaker) {
                          "You" -> palette.secondaryAccent
                          "Gemini" -> palette.accent
                          else -> palette.textMuted
                        },
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                      )
                      Text(
                        text = item.text,
                        color = palette.textPrimary,
                        fontSize = 10.5.sp,
                        modifier = Modifier.weight(1f)
                      )
                    }
                  }
                }
              }
            }
          }

          // Tool Call Verification Log
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.border)
          ) {
            Column(modifier = Modifier.padding(8.dp)) {
              Text(
                text = "TOOL EXECUTION LOG (${toolLogs.size})",
                color = palette.textSecondary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
              )
              Spacer(Modifier.height(4.dp))
              if (toolLogs.isEmpty()) {
                Text(
                  text = "No tool calls executed yet.",
                  color = palette.textMuted,
                  fontSize = 10.sp
                )
              } else {
                LazyColumn(
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 96.dp)
                    .testTag("live_voice_tool_logs"),
                  verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  items(toolLogs.reversed(), key = { it.id }) { log ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.Top,
                      horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                      Text(
                        text = if (log.success) "OK" else "ERR",
                        color = if (log.success) palette.positive else palette.danger,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                      )
                      Text(
                        text = "${log.toolName}(${log.argumentsSummary}) → ${log.resultMessage}",
                        color = palette.textPrimary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                      )
                    }
                  }
                }
              }
            }
          }

          if (isLiveActive) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              OutlinedTextField(
                value = quickText,
                onValueChange = { quickText = it },
                placeholder = {
                  Text("Or type a live command...", fontSize = 11.sp, color = palette.textMuted)
                },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(color = palette.textPrimary, fontSize = 11.5.sp),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = palette.accent,
                  unfocusedBorderColor = palette.border,
                  focusedContainerColor = palette.cardBg,
                  unfocusedContainerColor = palette.cardBg
                ),
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 44.dp)
                  .testTag("input_live_voice_text")
              )
              IconButton(
                onClick = {
                  val msg = quickText.trim()
                  if (msg.isNotEmpty()) {
                    onSendText(msg)
                    quickText = ""
                  }
                },
                enabled = quickText.isNotBlank(),
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (quickText.isNotBlank()) palette.accent else palette.cardBg)
                  .testTag("btn_live_voice_send_text")
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Send,
                  contentDescription = "Send command",
                  tint = if (quickText.isNotBlank()) palette.textOnAccent else palette.textMuted,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
          }
        }
      }
    }
  }
}
