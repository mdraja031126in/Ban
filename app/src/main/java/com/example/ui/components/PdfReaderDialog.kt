package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
fun PdfReaderDialog(
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  var pageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
  var currentPage by remember { mutableIntStateOf(0) }
  var totalPages by remember { mutableIntStateOf(0) }
  var pdfTitle by remember { mutableStateOf("No PDF loaded") }
  var pdfRendererState by remember { mutableStateOf<PdfRenderer?>(null) }
  var fileDescriptorState by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
  var isLoading by remember { mutableStateOf(false) }

  fun loadPdfFromUri(uri: Uri) {
    isLoading = true
    try {
      fileDescriptorState?.close()
      pdfRendererState?.close()

      val pfd = context.contentResolver.openFileDescriptor(uri, "r")
      if (pfd != null) {
        fileDescriptorState = pfd
        val renderer = PdfRenderer(pfd)
        pdfRendererState = renderer
        totalPages = renderer.pageCount
        currentPage = 0
        pdfTitle = uri.lastPathSegment ?: "Blueprint_Manual.pdf"

        if (totalPages > 0) {
          val page = renderer.openPage(0)
          val bmp = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
          page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          page.close()
          pageBitmap = bmp.asImageBitmap()
        }
      }
    } catch (e: Exception) {
      pdfTitle = "Error loading PDF: ${e.message}"
    } finally {
      isLoading = false
    }
  }

  val pdfPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      loadPdfFromUri(uri)
    }
  }

  // Cleanup on dispose
  DisposableEffect(Unit) {
    onDispose {
      try {
        pdfRendererState?.close()
        fileDescriptorState?.close()
      } catch (_: Throwable) {}
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange)
      ) {
        Text("Close Viewer")
      }
    },
    dismissButton = {
      Button(
        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
        colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
        border = BorderStroke(1.dp, BlenderOrange)
      ) {
        Icon(Icons.Default.PictureAsPdf, null, tint = BlenderOrange, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Open PDF File", color = TextPrimary)
      }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.MenuBook, null, tint = BlenderOrange)
        Text("3D Blueprint & PDF Reader", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .height(420.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(pdfTitle, color = TextSecondary, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
          if (totalPages > 0) {
            Text("Page ${currentPage + 1} of $totalPages", color = BlenderCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          }
        }

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(BlenderDarkBase)
            .border(1.dp, BlenderBorder, RoundedCornerShape(8.dp)),
          contentAlignment = Alignment.Center
        ) {
          val bmp = pageBitmap
          if (isLoading) {
            CircularProgressIndicator(color = BlenderOrange)
          } else if (bmp != null) {
            Image(
              bitmap = bmp,
              contentDescription = "PDF Page",
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(16.dp)
            ) {
              Icon(Icons.Default.PictureAsPdf, null, tint = TextMuted, modifier = Modifier.size(48.dp))
              Text("No PDF selected", color = TextSecondary, fontSize = 14.sp)
              Text("Tap 'Open PDF File' above to view blueprints, reference manuals, or CAD specs.", color = TextMuted, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
          }
        }

        if (totalPages > 1) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Button(
              onClick = {
                val renderer = pdfRendererState
                if (renderer != null && currentPage > 0) {
                  currentPage--
                  val page = renderer.openPage(currentPage)
                  val bmp = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                  page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                  page.close()
                  pageBitmap = bmp.asImageBitmap()
                }
              },
              enabled = currentPage > 0,
              colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg)
            ) {
              Icon(Icons.Default.ChevronLeft, null)
              Text("Prev")
            }

            Button(
              onClick = {
                val renderer = pdfRendererState
                if (renderer != null && currentPage < totalPages - 1) {
                  currentPage++
                  val page = renderer.openPage(currentPage)
                  val bmp = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                  page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                  page.close()
                  pageBitmap = bmp.asImageBitmap()
                }
              },
              enabled = currentPage < totalPages - 1,
              colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg)
            ) {
              Text("Next")
              Icon(Icons.Default.ChevronRight, null)
            }
          }
        }
      }
    },
    containerColor = BlenderPanelSurface,
    shape = RoundedCornerShape(12.dp)
  )
}
