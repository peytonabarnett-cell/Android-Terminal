package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.terminal.EditorFileState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalPalette

@Composable
fun NanoEditorView(
  editor: EditorFileState,
  fontSizeSp: Float,
  onContentChange: (String) -> Unit,
  onSave: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalTerminalPalette.current
  val isModified = editor.content != editor.originalContent
  val lines = editor.content.split('\n')

  BackHandler { onClose() }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(palette.background)
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding()
  ) {
    // GNU nano-style inverted top header
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(palette.surfaceElevated)
          .border(width = 1.dp, color = palette.border)
          .padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "GNU nano",
        color = palette.accent,
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
      )
      Text(
        text = if (editor.isNewFile) "${editor.fileName} [New]" else editor.fileName,
        color = palette.foreground,
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
      )
      Text(
        text = if (isModified) "Modified" else "Saved",
        color = if (isModified) palette.warning else palette.foregroundMuted,
        fontFamily = JetBrainsMonoFamily,
        fontSize = 12.sp,
      )
    }

    // Main monospace editor canvas with line-number gutter
    Box(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 12.dp)
    ) {
      Row(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(end = 10.dp),
          horizontalAlignment = Alignment.End,
        ) {
          lines.indices.forEach { idx ->
            Text(
              text = "${idx + 1}",
              color = palette.foregroundMuted.copy(alpha = 0.55f),
              fontFamily = JetBrainsMonoFamily,
              fontSize = fontSizeSp.sp,
              lineHeight = (fontSizeSp * 1.45f).sp,
            )
          }
        }

        BasicTextField(
          value = editor.content,
          onValueChange = onContentChange,
          textStyle =
            TextStyle(
              color = palette.foreground,
              fontFamily = JetBrainsMonoFamily,
              fontSize = fontSizeSp.sp,
              lineHeight = (fontSizeSp * 1.45f).sp,
            ),
          cursorBrush = SolidColor(palette.cursor),
          modifier = Modifier.weight(1f).fillMaxWidth().testTag("nano_editor_field"),
        )
      }
    }

    // Bottom nano shortcut bar
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(palette.surface)
          .border(width = 1.dp, color = palette.border)
          .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      NanoShortcutButton(
        shortcut = "^O",
        label = "Write Out",
        highlighted = isModified,
        testTag = "nano_save_button",
        onClick = onSave,
        modifier = Modifier.weight(1f),
      )
      NanoShortcutButton(
        shortcut = "^R",
        label = "Revert",
        highlighted = false,
        testTag = "nano_revert_button",
        onClick = { onContentChange(editor.originalContent) },
        modifier = Modifier.weight(1f),
      )
      NanoShortcutButton(
        shortcut = "^X",
        label = "Exit",
        highlighted = false,
        testTag = "nano_exit_button",
        onClick = onClose,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun NanoShortcutButton(
  shortcut: String,
  label: String,
  highlighted: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalTerminalPalette.current
  Row(
    modifier =
      modifier
        .defaultMinSize(minHeight = 48.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(if (highlighted) palette.accent.copy(alpha = 0.16f) else palette.surfaceElevated)
        .border(
          width = 1.dp,
          color = if (highlighted) palette.accent else palette.border,
          shape = RoundedCornerShape(8.dp),
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 8.dp)
        .testTag(testTag),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = shortcut,
      color = palette.background,
      fontFamily = JetBrainsMonoFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 11.sp,
      modifier =
        Modifier.clip(RoundedCornerShape(4.dp))
          .background(if (highlighted) palette.accent else palette.foreground)
          .padding(horizontal = 5.dp, vertical = 2.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      color = if (highlighted) palette.accent else palette.foreground,
      fontFamily = JetBrainsMonoFamily,
      fontSize = 12.sp,
      fontWeight = FontWeight.Medium,
    )
  }
}
