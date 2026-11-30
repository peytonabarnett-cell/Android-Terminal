package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.terminal.AnsiParser
import com.example.terminal.CursorStyle
import com.example.terminal.TerminalLine
import com.example.terminal.TerminalLineKind
import com.example.terminal.TerminalTabSession
import com.example.ui.TerminalUiState
import com.example.ui.TerminalViewModel
import com.example.ui.components.CommandSnippetsSheet
import com.example.ui.components.ExtraKeysBar
import com.example.ui.components.NanoEditorView
import com.example.ui.components.TerminalSettingsSheet
import com.example.ui.components.WorkspaceFilesSheet
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalPalette
import com.example.ui.theme.TerminalPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TerminalScreen(
  uiState: TerminalUiState,
  viewModel: TerminalViewModel,
  modifier: Modifier = Modifier,
) {
  val palette = LocalTerminalPalette.current
  val activeSession = uiState.activeSession ?: return
  val snackbarHostState = remember { SnackbarHostState() }
  val clipboardManager = LocalClipboardManager.current

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatus()
    }
  }

  val editor = activeSession.activeEditor
  if (editor != null) {
    NanoEditorView(
      editor = editor,
      fontSizeSp = uiState.prefs.fontSizeSp,
      onContentChange = viewModel::updateEditorContent,
      onSave = viewModel::saveEditorFile,
      onClose = viewModel::closeEditor,
      modifier = modifier,
    )
    return
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = palette.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .statusBarsPadding()
          .navigationBarsPadding()
          .imePadding()
    ) {
      val isWide = maxWidth >= 680.dp

      Row(modifier = Modifier.fillMaxSize()) {
        if (isWide) {
          WideWorkstationRail(
            uiState = uiState,
            displayCwd = viewModel.formatPromptPath(activeSession.cwd, activeSession.homeDir),
            onOpenDirectory = viewModel::openWorkspaceDirectory,
            onOpenFile = viewModel::openFileInEditor,
            onNavigateUp = viewModel::navigateWorkspaceUp,
            onRunSnippet = { cmd -> viewModel.runSnippet(cmd, executeImmediately = true) },
          )
        }

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
          TerminalHeaderBar(
            session = activeSession,
            onInterrupt = viewModel::sendCtrlC,
            onCopyAll = {
              val plain =
                activeSession.lines.joinToString("\n") { line ->
                  if (line.kind == TerminalLineKind.COMMAND) {
                    "${line.promptUserHost}:${line.promptPath}${line.promptSymbol} ${line.text}"
                  } else {
                    AnsiParser.stripAnsi(line.text)
                  }
                }
              clipboardManager.setText(AnnotatedString(plain))
              viewModel.showStatus("Copied terminal output to clipboard")
            },
            onOpenSnippets = { viewModel.setShowSnippetsSheet(true) },
            onOpenFiles = { viewModel.setShowFilesSheet(true) },
            onClear = viewModel::clearCurrentTerminal,
            onOpenSettings = { viewModel.setShowSettingsSheet(true) },
          )

          SessionTabStrip(
            sessions = uiState.sessions,
            activeSessionId = activeSession.id,
            onSelectTab = viewModel::selectTab,
            onCloseTab = viewModel::closeTab,
            onNewTab = viewModel::createNewTab,
          )

          TerminalCanvas(
            session = activeSession,
            fontSizeSp = uiState.prefs.fontSizeSp,
            cursorStyle = uiState.prefs.cursorStyle,
            wordWrap = uiState.prefs.wordWrap,
            showTimestamps = uiState.prefs.showTimestamps,
            displayCwd = viewModel.formatPromptPath(activeSession.cwd, activeSession.homeDir),
            onInputChange = viewModel::onCommandInputChanged,
            onSubmit = viewModel::submitCommand,
            modifier = Modifier.weight(1f).fillMaxWidth(),
          )

          ExtraKeysBar(
            ctrlActive = activeSession.ctrlSticky,
            altActive = activeSession.altSticky,
            isRunning = activeSession.isRunning,
            hapticEnabled = uiState.prefs.hapticFeedback,
            onExtraKey = viewModel::handleExtraKey,
            onInsertSymbol = viewModel::insertSymbolText,
            onCtrlC = viewModel::sendCtrlC,
          )
        }
      }
    }
  }

  if (uiState.showSnippetsSheet) {
    CommandSnippetsSheet(
      snippets = uiState.snippets,
      onRunSnippet = viewModel::runSnippet,
      onDismiss = { viewModel.setShowSnippetsSheet(false) },
    )
  }

  if (uiState.showFilesSheet) {
    WorkspaceFilesSheet(
      displayCwd = viewModel.formatPromptPath(activeSession.cwd, activeSession.homeDir),
      files = uiState.workspaceFiles,
      onNavigateUp = viewModel::navigateWorkspaceUp,
      onOpenDirectory = viewModel::openWorkspaceDirectory,
      onOpenFileInEditor = viewModel::openFileInEditor,
      onCreateFile = viewModel::createAndEditFile,
      onDismiss = { viewModel.setShowFilesSheet(false) },
    )
  }

  if (uiState.showSettingsSheet) {
    TerminalSettingsSheet(
      prefs = uiState.prefs,
      onSelectTheme = viewModel::updateTheme,
      onFontSizeChange = viewModel::updateFontSize,
      onCursorStyleChange = viewModel::updateCursorStyle,
      onToggleWordWrap = viewModel::toggleWordWrap,
      onToggleTimestamps = viewModel::toggleTimestamps,
      onToggleHaptic = viewModel::toggleHapticFeedback,
      onResetWorkspace = viewModel::resetWorkspace,
      onDismiss = { viewModel.setShowSettingsSheet(false) },
    )
  }
}

@Composable
private fun TerminalHeaderBar(
  session: TerminalTabSession,
  onInterrupt: () -> Unit,
  onCopyAll: () -> Unit,
  onOpenSnippets: () -> Unit,
  onOpenFiles: () -> Unit,
  onClear: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val palette = LocalTerminalPalette.current
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(palette.surface)
        .drawBehind {
          drawRect(
            brush =
              Brush.horizontalGradient(
                colors =
                  listOf(
                    palette.accent.copy(alpha = 0.12f),
                    Color.Transparent,
                  )
              )
          )
          drawLine(
            color = palette.border,
            start = Offset(0f, size.height),
            end = Offset(size.width, size.height),
            strokeWidth = 1.dp.toPx(),
          )
        }
        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f),
    ) {
      Box(
        modifier =
          Modifier.size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.accent.copy(alpha = 0.18f))
            .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = ">_",
          color = palette.accent,
          fontFamily = JetBrainsMonoFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp,
        )
      }
      Spacer(modifier = Modifier.width(10.dp))
      Column {
        Text(
          text = "Android Terminal",
          style = MaterialTheme.typography.titleSmall,
          color = palette.foreground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            if (session.isRunning) "running: ${session.runningCommandLabel}"
            else "${session.user}@${session.hostname}",
          fontFamily = JetBrainsMonoFamily,
          fontSize = 11.sp,
          color = if (session.isRunning) palette.warning else palette.foregroundMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      AnimatedVisibility(visible = session.isRunning) {
        IconButton(onClick = onInterrupt, modifier = Modifier.testTag("header_stop_button")) {
          Icon(
            imageVector = Icons.Filled.Stop,
            contentDescription = "Interrupt running process",
            tint = palette.error,
          )
        }
      }
      IconButton(onClick = onCopyAll, modifier = Modifier.testTag("header_copy_button")) {
        Icon(
          imageVector = Icons.Filled.ContentCopy,
          contentDescription = "Copy terminal output",
          tint = palette.foregroundMuted,
        )
      }
      IconButton(onClick = onOpenSnippets, modifier = Modifier.testTag("header_snippets_button")) {
        Icon(
          imageVector = Icons.Filled.Code,
          contentDescription = "Open Linux command library",
          tint = palette.accent,
        )
      }
      IconButton(onClick = onOpenFiles, modifier = Modifier.testTag("header_files_button")) {
        Icon(
          imageVector = Icons.Filled.FolderOpen,
          contentDescription = "Open workspace explorer",
          tint = palette.promptPath,
        )
      }
      IconButton(onClick = onClear, modifier = Modifier.testTag("header_clear_button")) {
        Icon(
          imageVector = Icons.Filled.CleaningServices,
          contentDescription = "Clear terminal",
          tint = palette.foregroundMuted,
        )
      }
      IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("header_settings_button")) {
        Icon(
          imageVector = Icons.Filled.Settings,
          contentDescription = "Terminal settings and themes",
          tint = palette.foregroundMuted,
        )
      }
    }
  }
}

@Composable
private fun SessionTabStrip(
  sessions: List<TerminalTabSession>,
  activeSessionId: String,
  onSelectTab: (String) -> Unit,
  onCloseTab: (String) -> Unit,
  onNewTab: () -> Unit,
) {
  val palette = LocalTerminalPalette.current
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(palette.background)
        .border(width = 1.dp, color = palette.border)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 8.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    sessions.forEach { tab ->
      val selected = tab.id == activeSessionId
      Row(
        modifier =
          Modifier.defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.surfaceElevated else palette.surface)
            .border(
              width = 1.dp,
              color = if (selected) palette.accent.copy(alpha = 0.7f) else palette.border,
              shape = RoundedCornerShape(8.dp),
            )
            .clickable { onSelectTab(tab.id) }
            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            .testTag("session_tab_${tab.index}"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(7.dp)
              .clip(CircleShape)
              .background(
                when {
                  tab.isRunning -> palette.warning
                  selected -> palette.accent
                  else -> palette.foregroundMuted.copy(alpha = 0.5f)
                }
              )
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = tab.title,
          fontFamily = JetBrainsMonoFamily,
          fontSize = 12.sp,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
          color = if (selected) palette.foreground else palette.foregroundMuted,
        )
        if (sessions.size > 1) {
          Spacer(modifier = Modifier.width(4.dp))
          Box(
            modifier =
              Modifier.size(24.dp)
                .clip(CircleShape)
                .clickable { onCloseTab(tab.id) }
                .testTag("close_tab_${tab.index}"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close ${tab.title}",
              tint = palette.foregroundMuted,
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }
    }

    Box(
      modifier =
        Modifier.size(36.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(palette.surface)
          .border(1.dp, palette.border, RoundedCornerShape(8.dp))
          .clickable(onClick = onNewTab)
          .testTag("new_tab_button"),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Filled.Add,
        contentDescription = "Open new terminal tab",
        tint = palette.accent,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun TerminalCanvas(
  session: TerminalTabSession,
  fontSizeSp: Float,
  cursorStyle: CursorStyle,
  wordWrap: Boolean,
  showTimestamps: Boolean,
  displayCwd: String,
  onInputChange: (String) -> Unit,
  onSubmit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalTerminalPalette.current
  val listState = rememberLazyListState()
  val focusRequester = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current

  LaunchedEffect(session.id, session.lines.size) {
    if (session.lines.isNotEmpty()) {
      listState.scrollToItem(session.lines.lastIndex)
    }
  }

  Column(
    modifier =
      modifier
        .background(palette.background)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
        ) {
          focusRequester.requestFocus()
          keyboardController?.show()
        }
  ) {
    // Scrollable terminal output history
    Box(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .let { base ->
            if (!wordWrap) base.horizontalScroll(rememberScrollState()) else base
          }
    ) {
      SelectionContainer {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          items(session.lines, key = { it.id }) { line ->
            TerminalLineRow(
              line = line,
              palette = palette,
              fontSizeSp = fontSizeSp,
              showTimestamps = showTimestamps,
            )
          }
        }
      }
    }

    // Active command prompt / stdin bar pinned at bottom of canvas
    ActivePromptInputBar(
      session = session,
      displayCwd = displayCwd,
      fontSizeSp = fontSizeSp,
      cursorStyle = cursorStyle,
      focusRequester = focusRequester,
      onInputChange = onInputChange,
      onSubmit = onSubmit,
    )
  }
}

@Composable
private fun TerminalLineRow(
  line: TerminalLine,
  palette: TerminalPalette,
  fontSizeSp: Float,
  showTimestamps: Boolean,
) {
  val timePrefix =
    remember(line.id, showTimestamps) {
      if (!showTimestamps) ""
      else {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        "[${fmt.format(Date(line.timestampMillis))}] "
      }
    }

  val annotated =
    remember(line.id, line.text, line.kind, palette, showTimestamps, timePrefix) {
      when (line.kind) {
        TerminalLineKind.COMMAND -> {
          buildAnnotatedString {
            if (timePrefix.isNotEmpty()) {
              withStyle(SpanStyle(color = palette.foregroundMuted.copy(alpha = 0.65f))) {
                append(timePrefix)
              }
            }
            if (line.exitCodeBadge != null && line.exitCodeBadge != 0) {
              withStyle(SpanStyle(color = palette.error, fontWeight = FontWeight.Bold)) {
                append("[${line.exitCodeBadge}] ")
              }
            }
            withStyle(SpanStyle(color = palette.promptUser, fontWeight = FontWeight.Bold)) {
              append(line.promptUserHost)
            }
            withStyle(SpanStyle(color = palette.foregroundMuted)) { append(":") }
            withStyle(SpanStyle(color = palette.promptPath, fontWeight = FontWeight.SemiBold)) {
              append(line.promptPath)
            }
            withStyle(SpanStyle(color = palette.promptSymbol, fontWeight = FontWeight.Bold)) {
              append("${line.promptSymbol} ")
            }
            withStyle(SpanStyle(color = palette.foreground)) { append(line.text) }
          }
        }
        TerminalLineKind.STDERR -> {
          val parsed = AnsiParser.parse(line.text, palette, defaultFg = palette.error)
          if (timePrefix.isEmpty()) parsed
          else buildAnnotatedString {
            withStyle(SpanStyle(color = palette.foregroundMuted.copy(alpha = 0.65f))) {
              append(timePrefix)
            }
            append(parsed)
          }
        }
        TerminalLineKind.SYSTEM -> {
          val parsed = AnsiParser.parse(line.text, palette, defaultFg = palette.warning)
          if (timePrefix.isEmpty()) parsed
          else buildAnnotatedString {
            withStyle(SpanStyle(color = palette.foregroundMuted.copy(alpha = 0.65f))) {
              append(timePrefix)
            }
            append(parsed)
          }
        }
        TerminalLineKind.BANNER,
        TerminalLineKind.STDOUT -> {
          val parsed = AnsiParser.parse(line.text, palette, defaultFg = palette.foreground)
          if (timePrefix.isEmpty()) parsed
          else buildAnnotatedString {
            withStyle(SpanStyle(color = palette.foregroundMuted.copy(alpha = 0.65f))) {
              append(timePrefix)
            }
            append(parsed)
          }
        }
      }
    }

  Text(
    text = annotated,
    fontFamily = JetBrainsMonoFamily,
    fontSize = fontSizeSp.sp,
    lineHeight = (fontSizeSp * 1.38f).sp,
  )
}

@Composable
private fun ActivePromptInputBar(
  session: TerminalTabSession,
  displayCwd: String,
  fontSizeSp: Float,
  cursorStyle: CursorStyle,
  focusRequester: FocusRequester,
  onInputChange: (String) -> Unit,
  onSubmit: () -> Unit,
) {
  val palette = LocalTerminalPalette.current
  val infiniteTransition = rememberInfiniteTransition(label = "cursor_blink")
  val cursorAlpha by
    infiniteTransition.animateFloat(
      initialValue = 1f,
      targetValue = 0.15f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 550),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "cursor_alpha",
    )

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .background(palette.surface.copy(alpha = 0.85f))
        .border(width = 1.dp, color = palette.border)
        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
  ) {
    // Prompt line context badge (user@host:~/cwd)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (session.lastExitCode != 0 && !session.isRunning) {
        Text(
          text = "ERR ${session.lastExitCode}",
          color = palette.error,
          fontFamily = JetBrainsMonoFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 10.sp,
          modifier =
            Modifier.clip(RoundedCornerShape(4.dp))
              .background(palette.error.copy(alpha = 0.16f))
              .padding(horizontal = 5.dp, vertical = 1.dp),
        )
      }
      Text(
        text =
          if (session.isRunning) "stdin › ${session.runningCommandLabel}"
          else "${session.user}@${session.hostname}:$displayCwd",
        fontFamily = JetBrainsMonoFamily,
        fontSize = 11.sp,
        color = if (session.isRunning) palette.warning else palette.promptPath,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (session.ctrlSticky) {
        Text(
          text = "CTRL+",
          color = palette.accent,
          fontFamily = JetBrainsMonoFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 10.sp,
        )
      }
      if (session.altSticky) {
        Text(
          text = "ALT+",
          color = palette.info,
          fontFamily = JetBrainsMonoFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 10.sp,
        )
      }
    }

    Spacer(modifier = Modifier.height(4.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = if (session.isRunning) "› " else "$ ",
        color = if (session.isRunning) palette.warning else palette.promptSymbol,
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = fontSizeSp.sp,
      )

      Box(
        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 32.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        if (session.commandInput.isEmpty()) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            BlinkingCursorIndicator(
              style = cursorStyle,
              color = palette.cursor.copy(alpha = cursorAlpha),
              fontSizeSp = fontSizeSp,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (session.isRunning) "Send input to process..." else "Enter Linux command...",
              color = palette.foregroundMuted.copy(alpha = 0.55f),
              fontFamily = JetBrainsMonoFamily,
              fontSize = fontSizeSp.sp,
            )
          }
        }

        BasicTextField(
          value = session.commandInput,
          onValueChange = onInputChange,
          singleLine = true,
          textStyle =
            TextStyle(
              color = palette.foreground,
              fontFamily = JetBrainsMonoFamily,
              fontSize = fontSizeSp.sp,
            ),
          cursorBrush = SolidColor(palette.cursor),
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Ascii,
              autoCorrectEnabled = false,
              imeAction = ImeAction.Send,
            ),
          keyboardActions = KeyboardActions(onSend = { onSubmit() }),
          modifier =
            Modifier.fillMaxWidth()
              .focusRequester(focusRequester)
              .testTag("terminal_command_input"),
        )
      }

      IconButton(
        onClick = onSubmit,
        modifier = Modifier.testTag("terminal_send_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
          contentDescription = "Execute command",
          tint = palette.accent,
        )
      }
    }
  }
}

@Composable
private fun BlinkingCursorIndicator(
  style: CursorStyle,
  color: Color,
  fontSizeSp: Float,
) {
  when (style) {
    CursorStyle.BLOCK ->
      Box(modifier = Modifier.width(8.dp).height((fontSizeSp + 3).dp).background(color))
    CursorStyle.BAR ->
      Box(modifier = Modifier.width(2.5.dp).height((fontSizeSp + 3).dp).background(color))
    CursorStyle.UNDERLINE ->
      Box(
        modifier = Modifier.width(9.dp).height((fontSizeSp + 3).dp),
        contentAlignment = Alignment.BottomStart,
      ) {
        Box(modifier = Modifier.fillMaxWidth().height(2.5.dp).background(color))
      }
  }
}

@Composable
private fun WideWorkstationRail(
  uiState: TerminalUiState,
  displayCwd: String,
  onOpenDirectory: (String) -> Unit,
  onOpenFile: (String) -> Unit,
  onNavigateUp: () -> Unit,
  onRunSnippet: (String) -> Unit,
) {
  val palette = LocalTerminalPalette.current
  Column(
    modifier =
      Modifier.width(248.dp)
        .fillMaxHeight()
        .background(palette.surface)
        .border(width = 1.dp, color = palette.border)
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Filled.Terminal,
          contentDescription = null,
          tint = palette.accent,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Workspace",
          style = MaterialTheme.typography.titleSmall,
          color = palette.foreground,
        )
      }
      Text(
        text = "..",
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        color = palette.promptPath,
        modifier =
          Modifier.clip(RoundedCornerShape(6.dp))
            .background(palette.surfaceElevated)
            .clickable(onClick = onNavigateUp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
      )
    }

    Text(
      text = displayCwd,
      fontFamily = JetBrainsMonoFamily,
      fontSize = 11.sp,
      color = palette.promptPath,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )

    LazyColumn(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      items(uiState.workspaceFiles, key = { it.path }) { item ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .clickable {
                if (item.isDirectory) onOpenDirectory(item.path) else onOpenFile(item.path)
              }
              .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (item.isDirectory) "▸ ${item.name}/" else "  ${item.name}",
            fontFamily = JetBrainsMonoFamily,
            fontSize = 12.sp,
            color =
              when {
                item.isDirectory -> palette.promptPath
                item.isExecutable -> palette.accent
                else -> palette.foreground
              },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    HorizontalDivider(color = palette.border)

    Text(
      text = "Quick Run",
      style = MaterialTheme.typography.titleSmall,
      color = palette.foreground,
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      uiState.snippets.take(4).forEach { snippet ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .background(palette.surfaceElevated)
              .clickable { onRunSnippet(snippet.command) }
              .padding(horizontal = 8.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = snippet.command,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.sp,
            color = palette.foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = "Run ${snippet.title}",
            tint = palette.accent,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}
