package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TerminalUserPrefs
import com.example.terminal.CommandSnippet
import com.example.terminal.CursorStyle
import com.example.terminal.WorkspaceFileItem
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalPalette
import com.example.ui.theme.TerminalPalettes
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandSnippetsSheet(
  snippets: List<CommandSnippet>,
  onRunSnippet: (command: String, executeImmediately: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalTerminalPalette.current
  val categories = remember(snippets) { listOf("All") + snippets.map { it.category }.distinct() }
  var selectedCategory by remember { mutableStateOf("All") }

  val filtered =
    remember(snippets, selectedCategory) {
      if (selectedCategory == "All") snippets else snippets.filter { it.category == selectedCategory }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
    contentColor = palette.foreground,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)
    ) {
      Text(
        text = "Linux Command Library",
        style = MaterialTheme.typography.headlineSmall,
        color = palette.foreground,
      )
      Text(
        text = "Tap a command to paste it or run immediately",
        style = MaterialTheme.typography.bodySmall,
        color = palette.foregroundMuted,
      )
      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        categories.forEach { category ->
          val selected = category == selectedCategory
          FilterChip(
            selected = selected,
            onClick = { selectedCategory = category },
            label = { Text(category) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = palette.accent.copy(alpha = 0.2f),
                selectedLabelColor = palette.accent,
                labelColor = palette.foregroundMuted,
              ),
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(filtered, key = { it.id }) { item ->
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surfaceElevated)
                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                .clickable { onRunSnippet(item.command, false) }
                .padding(12.dp)
                .testTag("snippet_card_${item.id}")
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.title,
                  style = MaterialTheme.typography.titleSmall,
                  color = palette.foreground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = item.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = palette.foregroundMuted,
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              IconButton(
                onClick = { onRunSnippet(item.command, true) },
                modifier = Modifier.testTag("snippet_run_${item.id}"),
              ) {
                Icon(
                  imageVector = Icons.Filled.PlayArrow,
                  contentDescription = "Run ${item.title}",
                  tint = palette.accent,
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "$ ${item.command}",
              fontFamily = JetBrainsMonoFamily,
              fontSize = 12.sp,
              color = palette.info,
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(6.dp))
                  .background(palette.background)
                  .padding(horizontal = 8.dp, vertical = 6.dp),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceFilesSheet(
  displayCwd: String,
  files: List<WorkspaceFileItem>,
  onNavigateUp: () -> Unit,
  onOpenDirectory: (String) -> Unit,
  onOpenFileInEditor: (String) -> Unit,
  onCreateFile: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalTerminalPalette.current
  var showCreateDialog by remember { mutableStateOf(false) }
  var newFileName by remember { mutableStateOf("") }

  if (showCreateDialog) {
    AlertDialog(
      onDismissRequest = { showCreateDialog = false },
      containerColor = palette.surfaceElevated,
      title = { Text("New Workspace File", color = palette.foreground) },
      text = {
        OutlinedTextField(
          value = newFileName,
          onValueChange = { newFileName = it },
          singleLine = true,
          label = { Text("Filename (e.g. script.sh)") },
          modifier = Modifier.fillMaxWidth().testTag("new_file_name_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (newFileName.isNotBlank()) {
              onCreateFile(newFileName)
              newFileName = ""
              showCreateDialog = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
        ) {
          Text("Create")
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
      },
    )
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
    contentColor = palette.foreground,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Workspace Explorer",
            style = MaterialTheme.typography.headlineSmall,
            color = palette.foreground,
          )
          Text(
            text = displayCwd,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 12.sp,
            color = palette.promptPath,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          IconButton(onClick = onNavigateUp, modifier = Modifier.testTag("files_up_button")) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Parent directory",
              tint = palette.foreground,
            )
          }
          IconButton(
            onClick = { showCreateDialog = true },
            modifier = Modifier.testTag("files_create_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Add,
              contentDescription = "Create new file",
              tint = palette.accent,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      if (files.isEmpty()) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(palette.surfaceElevated)
              .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "Empty directory. Tap + to create a file or run mkdir.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.foregroundMuted,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(files, key = { it.path }) { item ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .defaultMinSize(minHeight = 52.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(palette.surfaceElevated)
                  .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                  .clickable {
                    if (item.isDirectory) onOpenDirectory(item.path)
                    else onOpenFileInEditor(item.path)
                  }
                  .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector =
                  when {
                    item.isDirectory -> Icons.Filled.Folder
                    item.name.endsWith(".sh") -> Icons.Filled.Terminal
                    item.name.endsWith(".md") -> Icons.Filled.Description
                    else -> Icons.Filled.Code
                  },
                contentDescription = if (item.isDirectory) "Directory" else "File",
                tint =
                  when {
                    item.isDirectory -> palette.promptPath
                    item.isExecutable -> palette.accent
                    else -> palette.foregroundMuted
                  },
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (item.isDirectory) "${item.name}/" else item.name,
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 13.sp,
                  color = palette.foreground,
                )
                Text(
                  text =
                    if (item.isDirectory) "Directory • tap to cd"
                    else "${formatBytes(item.sizeBytes)}${if (item.isExecutable) " • +x" else ""} • tap to edit",
                  style = MaterialTheme.typography.bodySmall,
                  color = palette.foregroundMuted,
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalSettingsSheet(
  prefs: TerminalUserPrefs,
  onSelectTheme: (String) -> Unit,
  onFontSizeChange: (Float) -> Unit,
  onCursorStyleChange: (CursorStyle) -> Unit,
  onToggleWordWrap: () -> Unit,
  onToggleTimestamps: () -> Unit,
  onToggleHaptic: () -> Unit,
  onResetWorkspace: () -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalTerminalPalette.current

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = palette.surface,
    contentColor = palette.foreground,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Terminal Appearance & Shell",
        style = MaterialTheme.typography.headlineSmall,
        color = palette.foreground,
      )

      Text(
        text = "Color Scheme",
        style = MaterialTheme.typography.titleSmall,
        color = palette.foreground,
      )

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TerminalPalettes.all.chunked(2).forEach { rowPalettes ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            rowPalettes.forEach { p ->
              val selected = p.id == prefs.themeId
              Column(
                modifier =
                  Modifier.weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.background)
                    .border(
                      width = if (selected) 2.dp else 1.dp,
                      color = if (selected) p.accent else p.border,
                      shape = RoundedCornerShape(10.dp),
                    )
                    .clickable { onSelectTheme(p.id) }
                    .padding(10.dp)
                    .testTag("theme_option_${p.id}")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  listOf(p.promptUser, p.promptPath, p.warning, p.error).forEach { dotColor ->
                    Box(
                      modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor)
                    )
                  }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = p.name,
                  fontFamily = JetBrainsMonoFamily,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                  color = p.foreground,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = palette.border)

      Column {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Font Size (JetBrains Mono)",
            style = MaterialTheme.typography.titleSmall,
            color = palette.foreground,
          )
          Text(
            text = "${prefs.fontSizeSp.roundToInt()} sp",
            fontFamily = JetBrainsMonoFamily,
            fontSize = 13.sp,
            color = palette.accent,
          )
        }
        Slider(
          value = prefs.fontSizeSp,
          onValueChange = onFontSizeChange,
          valueRange = 10f..20f,
          steps = 9,
          colors =
            SliderDefaults.colors(
              thumbColor = palette.accent,
              activeTrackColor = palette.accent,
            ),
          modifier = Modifier.testTag("font_size_slider"),
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Cursor Style",
          style = MaterialTheme.typography.titleSmall,
          color = palette.foreground,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CursorStyle.entries.forEach { style ->
            val selected = prefs.cursorStyle == style
            FilterChip(
              selected = selected,
              onClick = { onCursorStyleChange(style) },
              label = { Text(style.label) },
              modifier = Modifier.weight(1f).testTag("cursor_style_${style.name.lowercase()}"),
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = palette.accent.copy(alpha = 0.2f),
                  selectedLabelColor = palette.accent,
                ),
            )
          }
        }
      }

      HorizontalDivider(color = palette.border)

      SettingToggleRow(
        title = "Word Wrap Long Output",
        subtitle = "Wrap lines to fit viewport width",
        checked = prefs.wordWrap,
        testTag = "toggle_word_wrap",
        onToggle = onToggleWordWrap,
      )
      SettingToggleRow(
        title = "Show Command Timestamps",
        subtitle = "Prefix terminal entries with HH:mm:ss",
        checked = prefs.showTimestamps,
        testTag = "toggle_timestamps",
        onToggle = onToggleTimestamps,
      )
      SettingToggleRow(
        title = "Key Haptic Feedback",
        subtitle = "Tactile pulse on extra-key taps",
        checked = prefs.hapticFeedback,
        testTag = "toggle_haptic",
        onToggle = onToggleHaptic,
      )

      OutlinedButton(
        onClick = onResetWorkspace,
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Refresh,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Restore Default ~/scripts & README")
      }
    }
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onToggle: () -> Unit,
) {
  val palette = LocalTerminalPalette.current
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .defaultMinSize(minHeight = 52.dp)
        .clickable(onClick = onToggle)
        .padding(vertical = 4.dp)
        .testTag(testTag),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(text = title, style = MaterialTheme.typography.titleSmall, color = palette.foreground)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = palette.foregroundMuted,
      )
    }
    Switch(checked = checked, onCheckedChange = { onToggle() })
  }
}

private fun formatBytes(bytes: Long): String =
  when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
  }
