package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

/**
 * Shared high-contrast UI primitives for IN3D Ultimate toolbars, panels, and dialogs.
 * Dynamically adapts to LocalStudioPalette (Black/White Monochrome & Studio themes).
 */
@Composable
fun StudioActionChip(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  selected: Boolean = false,
  enabled: Boolean = true,
  accentColor: Color = LocalStudioPalette.current.accent,
  containerColor: Color? = null,
  contentColor: Color? = null,
  testTag: String? = null
) {
  val palette = LocalStudioPalette.current
  val resolvedContainer = containerColor ?: if (selected) accentColor else palette.cardBg
  val resolvedContent = contentColor ?: if (selected) palette.textOnAccent else palette.textPrimary
  val effectiveContainer = if (enabled) resolvedContainer else palette.panelSurface
  val effectiveContent = if (enabled) resolvedContent else palette.textMuted
  val borderColor = when {
    !enabled -> palette.border.copy(alpha = 0.5f)
    selected -> accentColor.copy(alpha = 0.95f)
    else -> palette.border
  }

  Surface(
    modifier = modifier
      .heightIn(min = 34.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable(enabled = enabled, onClick = onClick)
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    shape = RoundedCornerShape(8.dp),
    color = effectiveContainer,
    border = BorderStroke(1.dp, borderColor),
    tonalElevation = if (selected) 3.dp else 1.dp
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (enabled && !selected) accentColor else effectiveContent,
          modifier = Modifier.size(16.dp)
        )
      }
      Text(
        text = label,
        color = effectiveContent,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
fun StudioCompactButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  enabled: Boolean = true,
  containerColor: Color = LocalStudioPalette.current.accent,
  contentColor: Color = LocalStudioPalette.current.textOnAccent,
  testTag: String? = null
) {
  val palette = LocalStudioPalette.current
  Button(
    onClick = onClick,
    enabled = enabled,
    colors = ButtonDefaults.buttonColors(
      containerColor = containerColor,
      contentColor = contentColor,
      disabledContainerColor = palette.panelSurface,
      disabledContentColor = palette.textMuted
    ),
    border = BorderStroke(
      1.dp,
      if (enabled) palette.borderBright else palette.border
    ),
    shape = RoundedCornerShape(8.dp),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    modifier = modifier
      .heightIn(min = 36.dp)
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (enabled) contentColor else palette.textMuted,
        modifier = Modifier.size(16.dp)
      )
      Spacer(Modifier.width(5.dp))
    }
    Text(
      text = label,
      color = if (enabled) contentColor else palette.textMuted,
      fontSize = 11.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
fun StudioPanelCloseButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  contentDescription: String = "Close",
  size: Dp = 36.dp,
  testTag: String? = null
) {
  val palette = LocalStudioPalette.current
  Surface(
    modifier = modifier
      .size(size)
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick)
      .minimumInteractiveComponentSize()
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    shape = RoundedCornerShape(8.dp),
    color = palette.cardBg,
    border = BorderStroke(1.dp, palette.border)
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
      Icon(
        imageVector = Icons.Default.Close,
        contentDescription = contentDescription,
        tint = palette.textPrimary,
        modifier = Modifier.size(18.dp)
      )
    }
  }
}

@Composable
fun StudioCancelButton(
  label: String = "Cancel",
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTag: String? = null
) {
  val palette = LocalStudioPalette.current
  OutlinedButton(
    onClick = onClick,
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = palette.cardBg,
      contentColor = palette.textPrimary
    ),
    border = BorderStroke(1.dp, palette.borderBright),
    shape = RoundedCornerShape(8.dp),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    modifier = modifier
      .minimumInteractiveComponentSize()
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
  ) {
    Text(label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
  }
}
