package com.example.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.diagnostics.DiagnosticLogEntry
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import com.example.diagnostics.LogSeverity
import com.example.ui.theme.*

@Composable
fun DeveloperDiagnosticsDialog(
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val logs by DiagnosticLogger.logs.collectAsState()

  var selectedCategory by remember { mutableStateOf<LogCategory?>(null) }
  var selectedSeverity by remember { mutableStateOf<LogSeverity?>(null) }
  var searchQuery by remember { mutableStateOf("") }
  var expandedEntryId by remember { mutableStateOf<Long?>(null) }
  var copyFeedback by remember { mutableStateOf<String?>(null) }

  val filteredLogs = remember(logs, selectedCategory, selectedSeverity, searchQuery) {
    logs.filter { entry ->
      val matchesCat = selectedCategory == null || entry.category == selectedCategory
      val matchesSev = selectedSeverity == null || entry.severity == selectedSeverity
      val matchesSearch = searchQuery.isBlank() ||
        entry.message.contains(searchQuery, ignoreCase = true) ||
        entry.module.contains(searchQuery, ignoreCase = true) ||
        (entry.errorCode?.contains(searchQuery, ignoreCase = true) ?: false)
      matchesCat && matchesSev && matchesSearch
    }.reversed()
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .fillMaxHeight(0.90f),
      shape = RoundedCornerShape(14.dp),
      color = BlenderPanelSurface,
      tonalElevation = 8.dp
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.BugReport, contentDescription = null, tint = BlenderOrange)
            Text(
              "Developer Diagnostics & Error Logs",
              color = TextPrimary,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold
            )
            Surface(
              color = BlenderCardBg,
              shape = RoundedCornerShape(12.dp)
            ) {
              Text(
                "${filteredLogs.size} logs",
                color = TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
              onClick = {
                val report = DiagnosticLogger.generateDiagnosticReport(context)
                DiagnosticLogger.copyToClipboard(context, report, "IN3D_Diagnostics_Report")
                copyFeedback = "Diagnostic report copied to clipboard!"
              },
              colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.height(34.dp).testTag("btn_export_diagnostic_report")
            ) {
              Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(4.dp))
              Text("Export Report", fontSize = 11.sp)
            }

            IconButton(
              onClick = { DiagnosticLogger.clear() },
              modifier = Modifier.size(34.dp)
            ) {
              Icon(Icons.Default.DeleteSweep, contentDescription = "Clear logs", tint = TextSecondary)
            }

            IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
              Icon(Icons.Default.Close, contentDescription = "Close", tint = TextPrimary)
            }
          }
        }

        if (copyFeedback != null) {
          Surface(
            color = BlenderGreen.copy(alpha = 0.2f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              copyFeedback ?: "",
              color = BlenderGreen,
              fontSize = 11.sp,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
          }
        }

        // Search & Category Filters
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search error description, module, error code...") },
          leadingIcon = { Icon(Icons.Default.Search, null, tint = TextSecondary) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Default.Clear, contentDescription = "Clear search", tint = TextSecondary)
              }
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().height(48.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = BlenderOrange,
            unfocusedBorderColor = BlenderBorder
          )
        )

        // Category Filter Chips
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          FilterChip(
            selected = selectedCategory == null,
            onClick = { selectedCategory = null },
            label = { Text("All Categories", fontSize = 11.sp) },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BlenderOrange, selectedLabelColor = Color.White),
            modifier = Modifier.height(30.dp)
          )
          LogCategory.entries.forEach { cat ->
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
              label = { Text(cat.label, fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BlenderOrange, selectedLabelColor = Color.White),
              modifier = Modifier.height(30.dp)
            )
          }
        }

        // Severity Filter Chips
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          FilterChip(
            selected = selectedSeverity == null,
            onClick = { selectedSeverity = null },
            label = { Text("All Levels", fontSize = 11.sp) },
            modifier = Modifier.height(28.dp)
          )
          LogSeverity.entries.forEach { sev ->
            val color = when (sev) {
              LogSeverity.ERROR -> BlenderRed
              LogSeverity.WARN -> BlenderYellow
              LogSeverity.INFO -> BlenderCyan
              LogSeverity.DEBUG -> TextSecondary
            }
            FilterChip(
              selected = selectedSeverity == sev,
              onClick = { selectedSeverity = if (selectedSeverity == sev) null else sev },
              label = { Text(sev.name, color = if (selectedSeverity == sev) Color.White else color, fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = color, selectedLabelColor = Color.White),
              modifier = Modifier.height(28.dp)
            )
          }
        }

        HorizontalDivider(color = BlenderBorder)

        // Log Entries List
        if (filteredLogs.isEmpty()) {
          Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("No diagnostic logs match current filters.", color = TextSecondary, fontSize = 13.sp)
          }
        } else {
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            items(filteredLogs, key = { it.id }) { entry ->
              DiagnosticLogItem(
                entry = entry,
                isExpanded = expandedEntryId == entry.id,
                onToggleExpand = {
                  expandedEntryId = if (expandedEntryId == entry.id) null else entry.id
                },
                onCopy = {
                  val text = "[${entry.formattedTime()}] [${entry.severity}] [${entry.category.label}] [${entry.module}] ${entry.message}\n" +
                    (if (entry.errorCode != null) "ErrorCode: ${entry.errorCode}\n" else "") +
                    (entry.stackTrace ?: "")
                  DiagnosticLogger.copyToClipboard(context, text, "IN3D_Error_Log")
                  copyFeedback = "Copied error log #${entry.id} to clipboard."
                }
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DiagnosticLogItem(
  entry: DiagnosticLogEntry,
  isExpanded: Boolean,
  onToggleExpand: () -> Unit,
  onCopy: () -> Unit
) {
  val sevColor = when (entry.severity) {
    LogSeverity.ERROR -> BlenderRed
    LogSeverity.WARN -> BlenderYellow
    LogSeverity.INFO -> BlenderCyan
    LogSeverity.DEBUG -> TextSecondary
  }

  Surface(
    color = BlenderCardBg,
    shape = RoundedCornerShape(8.dp),
    border = androidx.compose.foundation.BorderStroke(1.dp, if (entry.severity == LogSeverity.ERROR) BlenderRed.copy(alpha = 0.5f) else BlenderBorder),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Surface(
            color = sevColor.copy(alpha = 0.2f),
            shape = RoundedCornerShape(4.dp)
          ) {
            Text(
              entry.severity.name,
              color = sevColor,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
          Text(entry.category.label, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          Text("•", color = TextSecondary, fontSize = 11.sp)
          Text(entry.module, color = BlenderOrange, fontSize = 11.sp)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(entry.formattedTime(), color = TextSecondary, fontSize = 10.sp)
          IconButton(onClick = onCopy, modifier = Modifier.size(24.dp)) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Copy log", tint = TextSecondary, modifier = Modifier.size(13.dp))
          }
        }
      }

      if (entry.errorCode != null) {
        Text("Error Code: ${entry.errorCode}", color = BlenderRed, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
      }

      Text(
        entry.message,
        color = TextPrimary,
        fontSize = 12.sp
      )

      if (!entry.stackTrace.isNullOrBlank()) {
        TextButton(
          onClick = onToggleExpand,
          contentPadding = PaddingValues(0.dp),
          modifier = Modifier.height(24.dp)
        ) {
          Text(if (isExpanded) "Hide Stack Trace" else "Show Stack Trace", color = BlenderOrange, fontSize = 11.sp)
        }

        if (isExpanded) {
          Surface(
            color = BlenderDarkBase,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              entry.stackTrace,
              color = TextSecondary,
              fontFamily = FontFamily.Monospace,
              fontSize = 10.sp,
              modifier = Modifier.padding(8.dp)
            )
          }
        }
      }
    }
  }
}
