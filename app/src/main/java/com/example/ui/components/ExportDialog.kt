package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun ExportDialog(
  title: String,
  formatName: String,
  fileContent: String,
  onDismiss: () -> Unit
) {
  val clipboardManager = LocalClipboardManager.current
  var copied by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = {
          clipboardManager.setText(AnnotatedString(fileContent))
          copied = true
        },
        colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
        modifier = Modifier.testTag("btn_copy_export")
      ) {
        Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (copied) "Copied to Clipboard!" else "Copy to Clipboard")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Close", color = TextSecondary)
      }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.FileDownload, null, tint = BlenderOrange, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 300.dp)
      ) {
        Text("Format: $formatName (Ready for 3D Printing & Blender Import)", color = TextSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .background(BlenderDarkBase, RoundedCornerShape(6.dp))
            .verticalScroll(rememberScrollState())
            .padding(8.dp)
        ) {
          Text(
            fileContent.take(3000) + if (fileContent.length > 3000) "\n\n... [${fileContent.length - 3000} more characters truncated for preview]" else "",
            color = TextSecondary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
          )
        }
      }
    },
    containerColor = BlenderPanelSurface,
    shape = RoundedCornerShape(10.dp)
  )
}
