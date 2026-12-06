package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalStudioPalette

data class UniversalSearchEntry(
  val id: String,
  val title: String,
  val category: String,
  val subtitle: String,
  val keywords: String,
  val icon: ImageVector = Icons.Default.AutoAwesome,
  val onTrigger: () -> Unit
)

@Composable
fun UniversalSearchDialog(
  entries: List<UniversalSearchEntry>,
  onDismiss: () -> Unit
) {
  val palette = LocalStudioPalette.current
  var query by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf("All") }

  val categories = remember(entries) {
    listOf("All") + entries.map { it.category }.distinct()
  }

  val filtered = remember(entries, query, selectedCategory) {
    val q = query.trim().lowercase()
    entries.filter { entry ->
      val catMatch = selectedCategory == "All" || entry.category == selectedCategory
      if (!catMatch) return@filter false
      if (q.isEmpty()) return@filter true
      entry.title.lowercase().contains(q) ||
        entry.subtitle.lowercase().contains(q) ||
        entry.category.lowercase().contains(q) ||
        entry.keywords.lowercase().contains(q)
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = palette.panelSurface,
      border = BorderStroke(1.dp, palette.border),
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .widthIn(max = 580.dp)
        .heightIn(max = 620.dp)
        .testTag("dialog_universal_search")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = palette.accent)
            Column {
              Text(
                text = "Universal Tool & Command Search",
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = "Jump to any 3D primitive, modifier, suite, grid or setting",
                color = palette.textSecondary,
                fontSize = 11.sp
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("btn_close_universal_search")
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close Search", tint = palette.textSecondary)
          }
        }

        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Search tools, modifiers, skyboxes, suites...", fontSize = 13.sp) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.accent) },
          trailingIcon = {
            if (query.isNotEmpty()) {
              IconButton(onClick = { query = "" }) {
                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = palette.textSecondary)
              }
            }
          },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_universal_search"),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.accent,
            unfocusedBorderColor = palette.border,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            cursorColor = palette.accent
          )
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          categories.forEach { cat ->
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { selectedCategory = cat },
              label = { Text(cat, fontSize = 11.sp) }
            )
          }
        }

        if (filtered.isEmpty()) {
          Surface(
            color = palette.cardBg,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "No matching tools or settings found for \"$query\".",
              color = palette.textSecondary,
              fontSize = 12.sp,
              modifier = Modifier.padding(16.dp)
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f, fill = false)
              .heightIn(min = 180.dp, max = 380.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            items(filtered, key = { it.id }) { entry ->
              Surface(
                color = palette.cardBg,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    onDismiss()
                    entry.onTrigger()
                  }
                  .testTag("search_result_${entry.id}")
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  Icon(
                    imageVector = entry.icon,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp)
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = entry.title,
                      color = palette.textPrimary,
                      fontSize = 13.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                    Text(
                      text = entry.subtitle,
                      color = palette.textSecondary,
                      fontSize = 11.sp
                    )
                  }
                  Surface(
                    color = palette.panelSurface,
                    shape = RoundedCornerShape(6.dp)
                  ) {
                    Text(
                      text = entry.category,
                      color = palette.secondaryAccent,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Medium,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
