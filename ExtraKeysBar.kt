package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.ExtraKeyType
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalPalette

@Composable
fun ExtraKeysBar(
  ctrlActive: Boolean,
  altActive: Boolean,
  isRunning: Boolean,
  hapticEnabled: Boolean,
  onExtraKey: (ExtraKeyType) -> Unit,
  onInsertSymbol: (String) -> Unit,
  onCtrlC: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalTerminalPalette.current
  val haptic = LocalHapticFeedback.current

  fun triggerHaptic() {
    if (hapticEnabled) {
      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
  }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .background(palette.surface)
        .border(width = 1.dp, color = palette.border)
        .padding(horizontal = 6.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    // Primary Linux modifier & navigation keys
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      KeyChip(
        label = "ESC",
        active = false,
        testTag = "extra_key_esc",
        onClick = {
          triggerHaptic()
          onExtraKey(ExtraKeyType.ESC)
        },
      )
      KeyChip(
        label = "TAB",
        active = false,
        testTag = "extra_key_tab",
        onClick = {
          triggerHaptic()
          onExtraKey(ExtraKeyType.TAB)
        },
      )
      KeyChip(
        label = "CTRL",
        active = ctrlActive,
        testTag = "extra_key_ctrl",
        onClick = {
          triggerHaptic()
          onExtraKey(ExtraKeyType.CTRL)
        },
      )
      KeyChip(
        label = "ALT",
        active = altActive,
        testTag = "extra_key_alt",
        onClick = {
          triggerHaptic()
          onExtraKey(ExtraKeyType.ALT)
        },
      )
      KeyChip(
        label = "^C",
        active = isRunning,
        isDanger = isRunning,
        testTag = "extra_key_ctrl_c",
        onClick = {
          triggerHaptic()
          onCtrlC()
        },
      )
      KeyChip(
        label = "▲",
        active = false,
        testTag = "extra_key_up",
        onClick = {
          triggerHaptic()
          onExtraKey(ExtraKeyType.UP)
        },
      )
      KeyChip(
        label = "▼",
        active = false,
        testTag = "extra_key_down",
        onClick = {
          triggerHaptic()
          onExtraKey(ExtraKeyType.DOWN)
        },
      )
      listOf("-", "/", "|", ">", "~", "&", "$", "*", ";").forEach { sym ->
        KeyChip(
          label = sym,
          active = false,
          testTag = "extra_key_sym_$sym",
          onClick = {
            triggerHaptic()
            onInsertSymbol(sym)
          },
        )
      }
    }
  }
}

@Composable
private fun KeyChip(
  label: String,
  active: Boolean,
  testTag: String,
  isDanger: Boolean = false,
  onClick: () -> Unit,
) {
  val palette = LocalTerminalPalette.current
  val bg =
    when {
      isDanger -> palette.error.copy(alpha = 0.22f)
      active -> palette.accent.copy(alpha = 0.22f)
      else -> palette.surfaceElevated
    }
  val borderColor =
    when {
      isDanger -> palette.error
      active -> palette.accent
      else -> palette.border
    }
  val textColor =
    when {
      isDanger -> palette.error
      active -> palette.accent
      else -> palette.foreground
    }

  Box(
    modifier =
      Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(bg)
        .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(8.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 8.dp)
        .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = textColor,
      fontFamily = JetBrainsMonoFamily,
      fontWeight = if (active || isDanger) FontWeight.Bold else FontWeight.Medium,
      fontSize = 12.sp,
    )
  }
}
