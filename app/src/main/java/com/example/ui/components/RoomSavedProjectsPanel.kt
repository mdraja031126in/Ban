package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.database.ProjectMetadataEntity
import com.example.ui.theme.LocalStudioPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RoomProjectFilter(val label: String) {
  ALL("All"),
  PINNED("Pinned"),
  HIGH_VFX("High / Ultra")
}

/**
 * Main screen UI component displaying saved 3D projects directly from the Room database,
 * supporting search, filtering, pinning, project selection/opening, and confirmed deletion.
 */
@Composable
fun RoomSavedProjectsPanel(
  projects: List<ProjectMetadataEntity>,
  onSelectProject: (ProjectMetadataEntity) -> Unit,
  onDeleteProject: (ProjectMetadataEntity) -> Unit,
  onTogglePin: ((ProjectMetadataEntity) -> Unit)? = null,
  onRefresh: (() -> Unit)? = null,
  selectedFileName: String? = null,
  title: String = "Saved 3D Projects",
  modifier: Modifier = Modifier,
  listModifier: Modifier = Modifier,
  emptyHint: String = "No saved 3D projects in the local Room database yet.\nCreate or save a 3D scene to list and manage it here."
) {
  val palette = LocalStudioPalette.current
  var searchQuery by remember { mutableStateOf("") }
  var activeFilter by remember { mutableStateOf(RoomProjectFilter.ALL) }
  var sortByRecent by remember { mutableStateOf(true) }
  var pendingDeleteProject by remember { mutableStateOf<ProjectMetadataEntity?>(null) }

  val filteredProjects = remember(projects, searchQuery, activeFilter, sortByRecent) {
    val q = searchQuery.trim()
    val byFilter = projects.filter { entity ->
      val matchesQuery = q.isEmpty() ||
        entity.projectName.contains(q, ignoreCase = true) ||
        entity.fileName.contains(q, ignoreCase = true)
      val matchesFilter = when (activeFilter) {
        RoomProjectFilter.ALL -> true
        RoomProjectFilter.PINNED -> entity.isPinned
        RoomProjectFilter.HIGH_VFX -> entity.vfxQualityTier.uppercase() in setOf("HIGH", "ULTRA", "CINEMATIC")
      }
      matchesQuery && matchesFilter
    }
    val comparator = compareByDescending<ProjectMetadataEntity> { it.isPinned }.let { base ->
      if (sortByRecent) base.thenByDescending { it.modifiedAt }
      else base.thenBy { it.projectName.lowercase() }
    }
    byFilter.sortedWith(comparator)
  }

  val totalObjects = remember(projects) { projects.sumOf { it.objectCount } }
  val totalFaces = remember(projects) { projects.sumOf { it.totalFaces } }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(palette.panelBg)
      .border(1.dp, palette.border, RoundedCornerShape(14.dp))
      .padding(14.dp)
      .testTag("room_saved_projects_panel"),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    // Header + Summary + Sort & Refresh Actions
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          color = palette.textPrimary,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = "Room DB • ${projects.size} 3D files • $totalObjects objs • $totalFaces faces",
          color = palette.textSecondary,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Surface(
          color = palette.cardBg,
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.dp, palette.border),
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { sortByRecent = !sortByRecent }
            .minimumInteractiveComponentSize()
            .testTag("btn_room_projects_sort")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Sort,
              contentDescription = "Sort Room projects",
              tint = palette.accent,
              modifier = Modifier.size(16.dp)
            )
            Text(
              text = if (sortByRecent) "Recent" else "A - Z",
              color = palette.textPrimary,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }

        if (onRefresh != null) {
          IconButton(
            onClick = onRefresh,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(8.dp))
              .background(palette.cardBg)
              .border(1.dp, palette.border, RoundedCornerShape(8.dp))
              .testTag("btn_room_projects_refresh")
          ) {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = "Refresh Room projects",
              tint = palette.textPrimary,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }
    }

    // Search Input
    OutlinedTextField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      label = { Text("Search saved 3D files...") },
      singleLine = true,
      leadingIcon = {
        Icon(
          imageVector = Icons.Default.Search,
          contentDescription = null,
          tint = palette.textSecondary
        )
      },
      trailingIcon = {
        if (searchQuery.isNotEmpty()) {
          IconButton(
            onClick = { searchQuery = "" },
            modifier = Modifier.minimumInteractiveComponentSize()
          ) {
            Icon(
              imageVector = Icons.Default.Clear,
              contentDescription = "Clear search",
              tint = palette.textSecondary
            )
          }
        }
      },
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.border,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.textSecondary,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        cursorColor = palette.accent
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("room_projects_search")
    )

    // Filter Pills
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      val pinnedCount = remember(projects) { projects.count { it.isPinned } }
      val highVfxCount = remember(projects) {
        projects.count { it.vfxQualityTier.uppercase() in setOf("HIGH", "ULTRA", "CINEMATIC") }
      }
      for (filter in RoomProjectFilter.entries) {
        val count = when (filter) {
          RoomProjectFilter.ALL -> projects.size
          RoomProjectFilter.PINNED -> pinnedCount
          RoomProjectFilter.HIGH_VFX -> highVfxCount
        }
        val selected = activeFilter == filter
        Surface(
          color = if (selected) palette.accent else palette.cardBg,
          shape = RoundedCornerShape(20.dp),
          border = BorderStroke(1.dp, if (selected) palette.accentLight else palette.border),
          modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable { activeFilter = filter }
            .minimumInteractiveComponentSize()
            .testTag("chip_room_filter_${filter.name.lowercase()}")
        ) {
          Text(
            text = "${filter.label} ($count)",
            color = if (selected) palette.textOnAccent else palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
          )
        }
      }
    }

    // List or Empty State
    if (filteredProjects.isEmpty()) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(palette.panelSurface)
          .border(1.dp, palette.border, RoundedCornerShape(12.dp))
          .padding(horizontal = 16.dp, vertical = 24.dp)
          .testTag("room_projects_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Box(
          modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.cardBg)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Outlined.ViewInAr,
            contentDescription = "No saved 3D projects",
            tint = palette.accent,
            modifier = Modifier.size(28.dp)
          )
        }
        Text(
          text = if (projects.isEmpty()) "No Saved 3D Projects" else "No Matching 3D Files",
          color = palette.textPrimary,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold
        )
        Text(
          text = if (projects.isEmpty()) {
            emptyHint
          } else {
            "Try clearing your search or switching back to the All filter."
          },
          color = palette.textSecondary,
          fontSize = 12.sp,
          textAlign = TextAlign.Center
        )
      }
    } else {
      LazyColumn(
        modifier = listModifier
          .fillMaxWidth()
          .testTag("room_projects_list"),
        contentPadding = PaddingValues(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        items(
          items = filteredProjects,
          key = { it.fileName }
        ) { project ->
          RoomProjectItemCard(
            project = project,
            isSelected = project.fileName == selectedFileName,
            onSelect = { onSelectProject(project) },
            onTogglePin = onTogglePin?.let { toggleFn -> { toggleFn(project) } },
            onRequestDelete = { pendingDeleteProject = project }
          )
        }
      }
    }
  }

  pendingDeleteProject?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingDeleteProject = null },
      modifier = Modifier.testTag("dialog_confirm_delete_project"),
      containerColor = palette.panelSurface,
      shape = RoundedCornerShape(14.dp),
      title = {
        Text(
          text = "Delete 3D Project?",
          color = palette.textPrimary,
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Text(
          text = "Delete \"${target.projectName}\" (${target.fileName}) from the Room database and local storage? This action cannot be undone.",
          color = palette.textSecondary,
          fontSize = 13.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingDeleteProject = null
            onDeleteProject(target)
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.accent,
            contentColor = palette.textOnAccent
          ),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("btn_confirm_delete_project")
        ) {
          Text("Delete", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(
          onClick = { pendingDeleteProject = null },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("btn_cancel_delete_project")
        ) {
          Text("Cancel", color = palette.textSecondary)
        }
      }
    )
  }
}

@Composable
fun RoomProjectItemCard(
  project: ProjectMetadataEntity,
  isSelected: Boolean,
  onSelect: () -> Unit,
  onTogglePin: (() -> Unit)? = null,
  onRequestDelete: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  val dateLabel = remember(project.modifiedAt) {
    if (project.modifiedAt > 0L) {
      SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(project.modifiedAt))
    } else {
      "Saved scene"
    }
  }
  val borderColor = when {
    isSelected -> palette.accent
    project.isPinned -> palette.borderBright
    else -> palette.border
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .border(if (isSelected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
      .clickable(onClick = onSelect)
      .minimumInteractiveComponentSize()
      .testTag("room_project_item_${project.fileName}"),
    color = palette.cardBg,
    tonalElevation = if (isSelected) 4.dp else 1.dp,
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
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          if (project.isPinned) {
            Icon(
              imageVector = Icons.Default.PushPin,
              contentDescription = "Pinned",
              tint = palette.accent,
              modifier = Modifier.size(13.dp)
            )
          }
          Text(
            text = project.projectName,
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
        }

        Text(
          text = project.fileName,
          color = palette.textMuted,
          fontSize = 10.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text(
            text = "${project.objectCount} objs • ${project.totalFaces} faces",
            color = palette.secondaryAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Surface(
            color = palette.buttonSurface,
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, palette.border)
          ) {
            Text(
              text = project.vfxQualityTier,
              color = palette.textPrimary,
              fontSize = 9.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
          }
        }

        Text(
          text = "Modified $dateLabel",
          color = palette.textMuted,
          fontSize = 10.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      if (onTogglePin != null) {
        IconButton(
          onClick = onTogglePin,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("btn_pin_project_${project.fileName}")
        ) {
          Icon(
            imageVector = if (project.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
            contentDescription = if (project.isPinned) {
              "Unpin ${project.projectName}"
            } else {
              "Pin ${project.projectName}"
            },
            tint = if (project.isPinned) palette.accent else palette.textSecondary,
            modifier = Modifier.size(18.dp)
          )
        }
      }

      IconButton(
        onClick = onRequestDelete,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("btn_delete_project_${project.fileName}")
      ) {
        Icon(
          imageVector = Icons.Default.Delete,
          contentDescription = "Delete ${project.projectName}",
          tint = palette.danger,
          modifier = Modifier.size(19.dp)
        )
      }
    }
  }
}
