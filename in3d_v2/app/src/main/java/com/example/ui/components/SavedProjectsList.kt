package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.io.SavedProjectSummary
import com.example.ui.theme.BlenderBorder
import com.example.ui.theme.BlenderCardBg
import com.example.ui.theme.BlenderCyan
import com.example.ui.theme.BlenderDarkBase
import com.example.ui.theme.BlenderOrange
import com.example.ui.theme.BlenderPanelSurface
import com.example.ui.theme.BlenderRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Displays saved 3D projects in a LazyColumn with rendered scene thumbnails and project metadata.
 */
@Composable
fun SavedProjectsList(
  projects: List<SavedProjectSummary>,
  onSelectProject: (SavedProjectSummary) -> Unit,
  onDeleteProject: ((SavedProjectSummary) -> Unit)? = null,
  selectedFileName: String? = null,
  modifier: Modifier = Modifier,
  emptyHint: String = "No saved 3D projects yet.\nUse File -> Save Project to store your scene and thumbnail."
) {
  if (projects.isEmpty()) {
    Column(
      modifier = modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 28.dp)
        .testTag("saved_projects_empty"),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Box(
        modifier = Modifier
          .size(64.dp)
          .clip(RoundedCornerShape(16.dp))
          .background(BlenderCardBg)
          .border(1.dp, BlenderBorder, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Outlined.ViewInAr,
          contentDescription = "No saved projects",
          tint = BlenderOrange,
          modifier = Modifier.size(32.dp)
        )
      }
      Text(
        text = "No Saved 3D Projects",
        color = TextPrimary,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold
      )
      Text(
        text = emptyHint,
        color = TextSecondary,
        fontSize = 12.sp,
        textAlign = TextAlign.Center
      )
    }
    return
  }

  LazyColumn(
    modifier = modifier
      .fillMaxWidth()
      .testTag("saved_projects_lazy_column"),
    contentPadding = PaddingValues(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    items(
      items = projects,
      key = { it.fileName }
    ) { project ->
      SavedProjectItemCard(
        project = project,
        isSelected = project.fileName == selectedFileName,
        onClick = { onSelectProject(project) },
        onDelete = onDeleteProject?.let { deleteFn -> { deleteFn(project) } }
      )
    }
  }
}

@Composable
fun SavedProjectItemCard(
  project: SavedProjectSummary,
  isSelected: Boolean,
  onClick: () -> Unit,
  onDelete: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val dateLabel = remember(project.modifiedAt) {
    if (project.modifiedAt > 0L) {
      SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(project.modifiedAt))
    } else {
      "Saved scene"
    }
  }
  val borderColor = if (isSelected) BlenderOrange else BlenderBorder

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .border(1.dp, borderColor, RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .testTag("saved_project_item_${project.fileName}"),
    color = BlenderCardBg,
    tonalElevation = 2.dp,
    shape = RoundedCornerShape(12.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      ProjectThumbnail(
        thumbnailPath = project.thumbnailPath,
        projectName = project.projectName,
        objectCount = project.objectCount
      )

      Spacer(Modifier.width(12.dp))

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        Text(
          text = project.projectName,
          color = TextPrimary,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = "${project.objectCount} objects • ${project.totalFaces} faces",
          color = BlenderCyan,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = "Modified $dateLabel",
          color = TextMuted,
          fontSize = 10.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      if (onDelete != null) {
        Spacer(Modifier.width(6.dp))
        IconButton(
          onClick = onDelete,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("delete_saved_project_${project.fileName}")
        ) {
          Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = "Delete ${project.projectName}",
            tint = BlenderRed,
            modifier = Modifier.size(18.dp)
          )
        }
      }
    }
  }
}

@Composable
fun ProjectThumbnail(
  thumbnailPath: String?,
  projectName: String,
  objectCount: Int,
  modifier: Modifier = Modifier
) {
  val thumbnailBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = thumbnailPath) {
    value = if (!thumbnailPath.isNullOrBlank()) {
      withContext(Dispatchers.IO) {
        try {
          val file = File(thumbnailPath)
          if (file.exists() && file.length() > 0L) {
            BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
          } else null
        } catch (_: Throwable) {
          null
        }
      }
    } else {
      null
    }
  }

  Box(
    modifier = modifier
      .size(64.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(BlenderDarkBase)
      .border(1.dp, BlenderOrange.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
      .drawBehind {
        drawRect(
          brush = Brush.radialGradient(
            colors = listOf(
              BlenderOrange.copy(alpha = 0.16f),
              BlenderPanelSurface.copy(alpha = 0.9f)
            ),
            center = Offset(size.width * 0.35f, size.height * 0.3f),
            radius = size.maxDimension * 0.85f
          )
        )
      },
    contentAlignment = Alignment.Center
  ) {
    val bmp = thumbnailBitmap
    if (bmp != null) {
      Image(
        bitmap = bmp,
        contentDescription = "$projectName thumbnail",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    } else {
      // Fallback procedural 3D wireframe cube thumbnail when no PNG preview exists yet
      Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.52f
        val dx = w * 0.34f
        val dy = h * 0.18f
        val top = Offset(cx, cy - dy * 1.9f)
        val mid = Offset(cx, cy)
        val bot = Offset(cx, cy + dy * 1.9f)
        val leftTop = Offset(cx - dx, cy - dy * 0.95f)
        val rightTop = Offset(cx + dx, cy - dy * 0.95f)
        val leftBot = Offset(cx - dx, cy + dy * 0.95f)
        val rightBot = Offset(cx + dx, cy + dy * 0.95f)

        val topFace = Path().apply {
          moveTo(top.x, top.y)
          lineTo(rightTop.x, rightTop.y)
          lineTo(mid.x, mid.y)
          lineTo(leftTop.x, leftTop.y)
          close()
        }
        drawPath(topFace, color = BlenderOrange.copy(alpha = 0.25f))

        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val outer = Path().apply {
          moveTo(top.x, top.y)
          lineTo(rightTop.x, rightTop.y)
          lineTo(rightBot.x, rightBot.y)
          lineTo(bot.x, bot.y)
          lineTo(leftBot.x, leftBot.y)
          lineTo(leftTop.x, leftTop.y)
          close()
        }
        drawPath(outer, color = BlenderOrange, style = stroke)
        drawLine(BlenderCyan.copy(alpha = 0.85f), leftTop, mid, strokeWidth = 1.6.dp.toPx())
        drawLine(BlenderCyan.copy(alpha = 0.85f), rightTop, mid, strokeWidth = 1.6.dp.toPx())
        drawLine(BlenderCyan.copy(alpha = 0.85f), mid, bot, strokeWidth = 1.6.dp.toPx())
      }
    }

    Box(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(3.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(Color.Black.copy(alpha = 0.72f))
        .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
      Text(
        text = "${objectCount}obj",
        color = Color.White,
        fontSize = 8.sp,
        fontWeight = FontWeight.SemiBold
      )
    }
  }
}
