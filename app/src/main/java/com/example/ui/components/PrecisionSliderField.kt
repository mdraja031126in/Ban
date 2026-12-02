package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalStudioPalette
import java.util.Locale
import kotlin.math.abs

/**
 * Synchronized Slider + Numeric Input + Reset Field for precision 3D, color grading,
 * transform, camera, lighting, text, sticker, vehicle, and rigging parameter editing.
 */
@Composable
fun PrecisionSliderField(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  unit: String = "",
  decimals: Int = 2,
  defaultValue: Float? = null,
  accentColor: Color = LocalStudioPalette.current.accent,
  onChangeStarted: (() -> Unit)? = null,
  onChangeFinished: (() -> Unit)? = null,
  testTagPrefix: String? = null
) {
  val palette = LocalStudioPalette.current
  val focusManager = LocalFocusManager.current
  val clampedVal = value.coerceIn(range.start, range.endInclusive)

  fun formatVal(v: Float): String {
    val c = v.coerceIn(range.start, range.endInclusive)
    return if (decimals <= 0) {
      kotlin.math.round(c).toInt().toString()
    } else {
      String.format(Locale.US, "%.${decimals}f", c)
    }
  }

  var isFocused by remember { mutableStateOf(false) }
  var isDragging by remember { mutableStateOf(false) }
  var textValue by remember { mutableStateOf(formatVal(clampedVal)) }
  var lastSyncedValue by remember { mutableFloatStateOf(clampedVal) }

  LaunchedEffect(clampedVal, isFocused) {
    if (!isFocused && (abs(clampedVal - lastSyncedValue) > 1e-4f || textValue != formatVal(clampedVal))) {
      lastSyncedValue = clampedVal
      textValue = formatVal(clampedVal)
    }
  }

  fun commitCurrentText() {
    val parsed = textValue.trim().toFloatOrNull()
    if (parsed != null && parsed.isFinite()) {
      val clamped = parsed.coerceIn(range.start, range.endInclusive)
      onChangeStarted?.invoke()
      onValueChange(clamped)
      onChangeFinished?.invoke()
      lastSyncedValue = clamped
      textValue = formatVal(clamped)
    } else {
      textValue = formatVal(clampedVal)
    }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(2.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Text(
        text = label,
        color = palette.textPrimary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f)
      )

      Surface(
        color = palette.darkBase,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (isFocused) accentColor else palette.border),
        modifier = Modifier.widthIn(min = 66.dp, max = 96.dp).height(30.dp)
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.End
        ) {
          BasicTextField(
            value = textValue,
            onValueChange = { incoming ->
              textValue = incoming
              val parsed = incoming.trim().toFloatOrNull()
              if (parsed != null && parsed.isFinite() && parsed >= range.start && parsed <= range.endInclusive) {
                onChangeStarted?.invoke()
                onValueChange(parsed)
                onChangeFinished?.invoke()
                lastSyncedValue = parsed
              }
            },
            singleLine = true,
            textStyle = TextStyle(
              color = palette.textPrimary,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.End
            ),
            cursorBrush = SolidColor(accentColor),
            keyboardOptions = KeyboardOptions(
              keyboardType = KeyboardType.Decimal,
              imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
              onDone = {
                commitCurrentText()
                focusManager.clearFocus()
              }
            ),
            modifier = Modifier
              .weight(1f)
              .onFocusChanged { focusState ->
                val nowFocused = focusState.isFocused
                if (isFocused && !nowFocused) {
                  commitCurrentText()
                }
                isFocused = nowFocused
              }
              .let { if (testTagPrefix != null) it.testTag("${testTagPrefix}_input") else it }
          )
          if (unit.isNotBlank()) {
            Spacer(Modifier.width(3.dp))
            Text(
              text = unit,
              color = palette.textMuted,
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }

      if (defaultValue != null) {
        val resetTarget = defaultValue.coerceIn(range.start, range.endInclusive)
        IconButton(
          onClick = {
            onChangeStarted?.invoke()
            onValueChange(resetTarget)
            onChangeFinished?.invoke()
            lastSyncedValue = resetTarget
            textValue = formatVal(resetTarget)
          },
          modifier = Modifier
            .size(32.dp)
            .minimumInteractiveComponentSize()
            .let { if (testTagPrefix != null) it.testTag("${testTagPrefix}_reset") else it }
        ) {
          Icon(
            imageVector = Icons.Default.RestartAlt,
            contentDescription = "Reset $label",
            tint = if (abs(clampedVal - resetTarget) > 1e-3f) palette.textPrimary else palette.textMuted,
            modifier = Modifier.size(16.dp)
          )
        }
      }
    }

    Slider(
      value = clampedVal,
      onValueChange = { next ->
        if (!isDragging) {
          isDragging = true
          onChangeStarted?.invoke()
        }
        onValueChange(next)
        lastSyncedValue = next
        textValue = formatVal(next)
      },
      onValueChangeFinished = {
        isDragging = false
        onChangeFinished?.invoke()
      },
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = accentColor,
        activeTrackColor = accentColor,
        inactiveTrackColor = palette.border
      ),
      modifier = Modifier
        .fillMaxWidth()
        .height(26.dp)
        .let { if (testTagPrefix != null) it.testTag("${testTagPrefix}_slider") else it }
    )
  }
}
