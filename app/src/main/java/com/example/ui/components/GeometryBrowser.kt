package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

data class GeometryPrimitiveSpec(
  val id: String,
  val label: String,
  val icon: ImageVector,
  val accent: Color = Color.Unspecified
)

val DefaultGeometryPrimitives: List<GeometryPrimitiveSpec> = listOf(
  GeometryPrimitiveSpec("cube", "Cube", Icons.Default.CheckBoxOutlineBlank),
  GeometryPrimitiveSpec("sphere", "Sphere", Icons.Default.Circle),
  GeometryPrimitiveSpec("cylinder", "Cylinder", Icons.Default.ViewAgenda),
  GeometryPrimitiveSpec("cone", "Cone", Icons.Default.ChangeHistory),
  GeometryPrimitiveSpec("torus", "Torus", Icons.Default.DonutLarge),
  GeometryPrimitiveSpec("plane", "Plane", Icons.Default.CropLandscape),
  GeometryPrimitiveSpec("icosphere", "Icosphere", Icons.Default.Hexagon),
  GeometryPrimitiveSpec("capsule", "Capsule", Icons.Default.Medication),
  GeometryPrimitiveSpec("pyramid", "Pyramid", Icons.Default.Details),
  GeometryPrimitiveSpec("suzanne", "Suzanne", Icons.Default.Face),
  GeometryPrimitiveSpec("robot", "Robot Figure", Icons.Default.SmartToy),
  GeometryPrimitiveSpec("character", "Character", Icons.Default.AccessibilityNew)
)

@Composable
fun GeometryBrowser(
  onAddPrimitive: (String) -> Unit,
  modifier: Modifier = Modifier,
  primitives: List<GeometryPrimitiveSpec> = DefaultGeometryPrimitives,
  onOpenFullBrowser: (() -> Unit)? = null,
  onClose: (() -> Unit)? = null
) {
  val palette = LocalStudioPalette.current
  Surface(
    modifier = modifier.testTag("geometry_browser"),
    shape = RoundedCornerShape(14.dp),
    color = palette.panelSurface.copy(alpha = 0.96f),
    border = BorderStroke(1.dp, palette.border),
    tonalElevation = 6.dp,
    shadowElevation = 8.dp
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Category,
            contentDescription = "Geometry Browser",
            tint = palette.accent,
            modifier = Modifier.size(18.dp)
          )
          Text(
            text = "Geometry Browser",
            color = palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (onOpenFullBrowser != null) {
            TextButton(
              onClick = onOpenFullBrowser,
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.heightIn(min = 36.dp).testTag("btn_open_full_geometry_browser")
            ) {
              Text("40+ Shapes & Core", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
          }
          if (onClose != null) {
            TextButton(
              onClick = onClose,
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.heightIn(min = 36.dp).testTag("btn_cancel_geometry_browser")
            ) {
              Text("Cancel", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            IconButton(
              onClick = onClose,
              modifier = Modifier.size(36.dp).testTag("btn_close_geometry_browser")
            ) {
              Icon(Icons.Default.Close, contentDescription = "Close Geometry Browser", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      // Primary 3D Primitives Row (Always 1-tap reachable: Cube, Sphere, Cylinder, etc.)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        primitives.forEach { spec ->
          val tint = if (spec.accent == Color.Unspecified) palette.accent else spec.accent
          Button(
            onClick = { onAddPrimitive(spec.id) },
            colors = ButtonDefaults.buttonColors(
              containerColor = palette.cardBg,
              contentColor = palette.textPrimary
            ),
            border = BorderStroke(1.dp, palette.borderBright),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("btn_add_primitive_${spec.id}")
          ) {
            Icon(
              imageVector = spec.icon,
              contentDescription = "Add ${spec.label}",
              tint = tint,
              modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = spec.label,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.textPrimary,
              maxLines = 1
            )
          }
        }
      }
    }
  }
}
