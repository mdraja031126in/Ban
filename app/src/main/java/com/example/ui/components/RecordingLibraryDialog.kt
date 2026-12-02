package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.example.io.RecordedItem
import java.io.File

private fun resolvePlayableUri(context: Context, item: RecordedItem): Uri? {
  return if (!item.contentUri.isNullOrBlank()) {
    Uri.parse(item.contentUri)
  } else {
    val file = File(item.filePath)
    if (file.exists()) {
      FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } else null
  }
}

@Composable
fun RecordingLibraryDialog(
  items: List<RecordedItem>,
  onDismiss: () -> Unit,
  onDelete: (RecordedItem) -> Unit,
  onRename: (RecordedItem, String) -> Unit,
  pendingRetryPath: String? = null,
  lastError: String? = null,
  onRetrySave: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  var renameTarget by remember { mutableStateOf<RecordedItem?>(null) }
  var newNameText by remember { mutableStateOf("") }
  var previewTarget by remember { mutableStateOf<RecordedItem?>(null) }

  val hasPendingRetry = pendingRetryPath != null || items.any { it.isPendingRetry }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      modifier = modifier
        .fillMaxWidth()
        .heightIn(max = 640.dp)
        .testTag("dialog_recording_library"),
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp
    ) {
      Column(
        modifier = Modifier
          .padding(20.dp)
          .fillMaxWidth()
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              Icons.Default.VideoLibrary,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(24.dp)
            )
            Text(
              "Recording & Captures Library",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        Spacer(Modifier.height(4.dp))
        Text(
          "MP4 recordings saved to Movies/IN3D Ultimate and rendered 3D captures.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (hasPendingRetry || !lastError.isNullOrBlank()) {
          Spacer(Modifier.height(8.dp))
          Surface(
            color = Color(0xFF4E2600),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  lastError ?: "Pending recording waiting to save to Gallery",
                  fontSize = 11.sp,
                  color = Color(0xFFFFE0B2)
                )
              }
              if (pendingRetryPath != null) {
                Button(
                  onClick = onRetrySave,
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier.height(30.dp)
                ) {
                  Text("Retry Save", fontSize = 11.sp)
                }
              }
            }
          }
        }

        Spacer(Modifier.height(14.dp))

        if (items.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f, fill = false)
              .height(180.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Icon(
                Icons.Default.VideocamOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(40.dp)
              )
              Text(
                "No recordings yet",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Text(
                "Use the REC button or Camera icon to capture videos and photos.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
              )
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier
              .weight(1f, fill = false)
              .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(items, key = { it.id }) { item ->
              RecordedItemRow(
                item = item,
                onPlay = {
                  if (item.isVideo) {
                    previewTarget = item
                  } else {
                    resolvePlayableUri(context, item)?.let { uri ->
                      runCatching {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                          setDataAndType(uri, "image/png")
                          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(intent)
                      }
                    }
                  }
                },
                onShare = {
                  try {
                    val uri = resolvePlayableUri(context, item) ?: return@RecordedItemRow
                    val intent = Intent(Intent.ACTION_SEND).apply {
                      type = if (item.isVideo) "video/mp4" else "image/png"
                      putExtra(Intent.EXTRA_STREAM, uri)
                      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share ${item.fileName}"))
                  } catch (e: Throwable) {
                    e.printStackTrace()
                  }
                },
                onRenameClick = {
                  renameTarget = item
                  newNameText = item.fileName.substringBeforeLast(".")
                },
                onDelete = { onDelete(item) }
              )
            }
          }
        }

        Spacer(Modifier.height(14.dp))

        Button(
          onClick = onDismiss,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp)
        ) {
          Text("Done")
        }
      }
    }
  }

  // In-app Video Player Dialog
  previewTarget?.let { target ->
    val videoUri = remember(target) { resolvePlayableUri(context, target) }
    Dialog(onDismissRequest = { previewTarget = null }) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              target.fileName,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { previewTarget = null }, modifier = Modifier.size(28.dp)) {
              Icon(Icons.Default.Close, contentDescription = "Close Player")
            }
          }

          if (videoUri != null) {
            AndroidView(
              factory = { ctx ->
                VideoView(ctx).apply {
                  val controller = MediaController(ctx)
                  controller.setAnchorView(this)
                  setMediaController(controller)
                  setVideoURI(videoUri)
                  setOnPreparedListener { mp ->
                    mp.isLooping = true
                    start()
                  }
                }
              },
              modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black)
            )
          } else {
            Text("Unable to load video file.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            OutlinedButton(
              onClick = {
                videoUri?.let { uri ->
                  runCatching {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                      setDataAndType(uri, "video/mp4")
                      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(intent)
                  }
                }
              }
            ) {
              Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Open in Gallery", fontSize = 12.sp)
            }
            Button(onClick = { previewTarget = null }) {
              Text("Close", fontSize = 12.sp)
            }
          }
        }
      }
    }
  }

  // Rename Dialog
  if (renameTarget != null) {
    AlertDialog(
      onDismissRequest = { renameTarget = null },
      title = { Text("Rename Capture") },
      text = {
        OutlinedTextField(
          value = newNameText,
          onValueChange = { newNameText = it },
          label = { Text("File Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            renameTarget?.let { onRename(it, newNameText) }
            renameTarget = null
          }
        ) {
          Text("Rename")
        }
      },
      dismissButton = {
        TextButton(onClick = { renameTarget = null }) {
          Text("Cancel")
        }
      }
    )
  }
}

@Composable
private fun RecordedItemRow(
  item: RecordedItem,
  onPlay: () -> Unit,
  onShare: () -> Unit,
  onRenameClick: () -> Unit,
  onDelete: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    modifier = Modifier.fillMaxWidth().clickable { onPlay() }
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      // Icon Thumbnail / Play Trigger
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(if (item.isVideo) Color(0xFF2E7D32).copy(alpha = 0.2f) else Color(0xFF1976D2).copy(alpha = 0.2f))
          .clickable { onPlay() },
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = if (item.isVideo) Icons.Default.PlayCircleOutline else Icons.Default.Image,
          contentDescription = if (item.isVideo) "Play Video" else "View Image",
          tint = if (item.isVideo) Color(0xFF4CAF50) else Color(0xFF42A5F5),
          modifier = Modifier.size(24.dp)
        )
      }

      // Details
      Column(
        modifier = Modifier.weight(1f)
      ) {
        Text(
          text = item.fileName,
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = "${item.resolution} • ${item.formattedSize} ${if (item.isVideo) "• ${item.formattedDuration}" else ""}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
          text = "${item.storageLocation} • ${item.formattedDate}",
          style = MaterialTheme.typography.labelSmall,
          color = if (item.isPendingRetry) Color(0xFFFFB74D) else MaterialTheme.colorScheme.outline,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      // Actions
      IconButton(onClick = onShare, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Default.Share, contentDescription = "Share", modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = onRenameClick, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Default.Edit, contentDescription = "Rename", modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
      }
    }
  }
}

