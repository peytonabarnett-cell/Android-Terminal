package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TerminalPreferencesRepository
import com.example.data.TerminalUserPrefs
import com.example.terminal.BuiltinResult
import com.example.terminal.CommandSnippet
import com.example.terminal.CursorStyle
import com.example.terminal.EditorFileState
import com.example.terminal.ShellEngine
import com.example.terminal.TerminalLine
import com.example.terminal.TerminalLineKind
import com.example.terminal.TerminalTabSession
import com.example.terminal.WorkspaceFileItem
import com.example.terminal.WorkspaceInitializer
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ExtraKeyType {
  ESC,
  TAB,
  CTRL,
  ALT,
  UP,
  DOWN,
  LEFT,
  RIGHT,
  HOME,
  END,
}

data class TerminalUiState(
  val sessions: List<TerminalTabSession> = emptyList(),
  val activeSessionId: String = "",
  val prefs: TerminalUserPrefs = TerminalUserPrefs(),
  val workspaceFiles: List<WorkspaceFileItem> = emptyList(),
  val snippets: List<CommandSnippet> = WorkspaceInitializer.curatedSnippets,
  val showSnippetsSheet: Boolean = false,
  val showSettingsSheet: Boolean = false,
  val showFilesSheet: Boolean = false,
  val statusMessage: String? = null,
) {
  val activeSession: TerminalTabSession?
    get() = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()
}

class TerminalViewModel(application: Application) : AndroidViewModel(application) {

  private val prefsRepo = TerminalPreferencesRepository(application)
  private val shellEngine = ShellEngine()
  private val homeDir: File = WorkspaceInitializer.ensureHomeWorkspace(application)
  private val lineIdCounter = AtomicLong(1L)
  private val tabCounter = AtomicInteger(1)
  private val runningJobs = mutableMapOf<String, Job>()

  private val _uiState = MutableStateFlow(TerminalUiState())
  val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      val initialPrefs = prefsRepo.prefsFlow.first()
      val initialSession = createSession(history = initialPrefs.savedHistory)
      _uiState.update {
        it.copy(
          sessions = listOf(initialSession),
          activeSessionId = initialSession.id,
          prefs = initialPrefs,
          workspaceFiles = shellEngine.listDirectory(initialSession.cwd),
        )
      }
      prefsRepo.prefsFlow.collect { updatedPrefs ->
        _uiState.update { it.copy(prefs = updatedPrefs) }
      }
    }
  }

  private fun createSession(history: List<String> = emptyList()): TerminalTabSession {
    val index = tabCounter.getAndIncrement()
    val user = shellEngine.detectUserName()
    val host = shellEngine.detectHostName()
    val bannerLines =
      shellEngine.buildStartupBanner(homeDir).map {
        it.copy(id = lineIdCounter.getAndIncrement())
      }
    return TerminalTabSession(
      id = UUID.randomUUID().toString(),
      index = index,
      title = "sh-$index",
      cwd = homeDir.absolutePath,
      homeDir = homeDir.absolutePath,
      user = user,
      hostname = host,
      lines = bannerLines,
      commandHistory = history,
      envVars = shellEngine.createDefaultEnv(homeDir),
      aliases = shellEngine.createDefaultAliases(),
    )
  }

  fun createNewTab() {
    val currentHistory = _uiState.value.activeSession?.commandHistory ?: _uiState.value.prefs.savedHistory
    val newSession = createSession(history = currentHistory)
    _uiState.update { state ->
      state.copy(
        sessions = state.sessions + newSession,
        activeSessionId = newSession.id,
        workspaceFiles = shellEngine.listDirectory(newSession.cwd),
      )
    }
  }

  fun selectTab(sessionId: String) {
    val target = _uiState.value.sessions.firstOrNull { it.id == sessionId } ?: return
    _uiState.update {
      it.copy(
        activeSessionId = sessionId,
        workspaceFiles = shellEngine.listDirectory(target.cwd),
      )
    }
  }

  fun closeTab(sessionId: String) {
    runningJobs.remove(sessionId)?.cancel()
    shellEngine.interruptProcess(sessionId)

    val currentSessions = _uiState.value.sessions
    if (currentSessions.size <= 1) {
      // Reset the single remaining tab cleanly
      val fresh = createSession(history = currentSessions.firstOrNull()?.commandHistory ?: emptyList())
      _uiState.update {
        it.copy(
          sessions = listOf(fresh),
          activeSessionId = fresh.id,
          workspaceFiles = shellEngine.listDirectory(fresh.cwd),
        )
      }
      return
    }

    val idx = currentSessions.indexOfFirst { it.id == sessionId }
    val remaining = currentSessions.filterNot { it.id == sessionId }
    val nextActive =
      if (_uiState.value.activeSessionId == sessionId) {
        remaining[idx.coerceAtMost(remaining.lastIndex)]
      } else {
        remaining.firstOrNull { it.id == _uiState.value.activeSessionId } ?: remaining.first()
      }

    _uiState.update {
      it.copy(
        sessions = remaining,
        activeSessionId = nextActive.id,
        workspaceFiles = shellEngine.listDirectory(nextActive.cwd),
      )
    }
  }

  fun onCommandInputChanged(newText: String) {
    val session = _uiState.value.activeSession ?: return
    if (session.ctrlSticky && newText.length == session.commandInput.length + 1) {
      val typedChar = findInsertedChar(session.commandInput, newText)
      if (typedChar != null && handleCtrlShortcut(session, typedChar)) {
        return
      }
    }
    updateSession(session.id) {
      it.copy(
        commandInput = newText,
        ctrlSticky = false,
        altSticky = false,
      )
    }
  }

  private fun findInsertedChar(old: String, new: String): Char? {
    if (new.length != old.length + 1) return null
    for (i in old.indices) {
      if (old[i] != new[i]) return new[i]
    }
    return new.lastOrNull()
  }

  private fun handleCtrlShortcut(session: TerminalTabSession, ch: Char): Boolean {
    return when (ch.lowercaseChar()) {
      'c' -> {
        sendCtrlC()
        true
      }
      'l' -> {
        clearCurrentTerminal()
        updateSession(session.id) { it.copy(ctrlSticky = false) }
        true
      }
      'u' -> {
        updateSession(session.id) { it.copy(commandInput = "", ctrlSticky = false) }
        true
      }
      'd' -> {
        updateSession(session.id) { it.copy(ctrlSticky = false) }
        if (session.commandInput.isEmpty() && !session.isRunning) {
          closeTab(session.id)
        }
        true
      }
      else -> false
    }
  }

  fun submitCommand() {
    val session = _uiState.value.activeSession ?: return
    val raw = session.commandInput

    if (session.isRunning) {
      // Forward input to running interactive process stdin
      appendLines(
        session.id,
        listOf(
          TerminalLine(
            id = lineIdCounter.getAndIncrement(),
            text = raw,
            kind = TerminalLineKind.STDOUT,
          )
        ),
      )
      updateSession(session.id) { it.copy(commandInput = "") }
      viewModelScope.launch(Dispatchers.IO) {
        shellEngine.sendInputToRunningProcess(session.id, raw)
      }
      return
    }

    val trimmed = raw.trim()
    val promptPath = shellEngine.formatPromptPath(session.cwd, session.homeDir)
    val promptLine =
      TerminalLine(
        id = lineIdCounter.getAndIncrement(),
        text = raw,
        kind = TerminalLineKind.COMMAND,
        promptUserHost = "${session.user}@${session.hostname}",
        promptPath = promptPath,
        promptSymbol = "$",
        exitCodeBadge = if (session.lastExitCode != 0) session.lastExitCode else null,
      )

    if (trimmed.isEmpty()) {
      appendLines(session.id, listOf(promptLine))
      updateSession(session.id) {
        it.copy(commandInput = "", historyCursor = -1, draftBeforeHistory = "")
      }
      return
    }

    val updatedHistory =
      if (session.commandHistory.lastOrNull() == trimmed) session.commandHistory
      else (session.commandHistory + trimmed).takeLast(120)

    viewModelScope.launch { prefsRepo.saveCommandHistory(updatedHistory) }

    appendLines(session.id, listOf(promptLine))
    updateSession(session.id) {
      it.copy(
        commandInput = "",
        commandHistory = updatedHistory,
        historyCursor = -1,
        draftBeforeHistory = "",
        ctrlSticky = false,
        altSticky = false,
      )
    }

    when (val builtin = shellEngine.tryHandleBuiltin(trimmed, session)) {
      is BuiltinResult.Handled -> applyBuiltinResult(session.id, builtin)
      is BuiltinResult.NotHandled -> runSystemCommand(session.id, trimmed)
    }
  }

  private fun applyBuiltinResult(sessionId: String, result: BuiltinResult.Handled) {
    if (result.clearTerminal) {
      updateSession(sessionId) { it.copy(lines = emptyList(), lastExitCode = 0) }
      return
    }
    if (result.closeTab) {
      closeTab(sessionId)
      return
    }
    if (result.switchThemeId != null) {
      updateTheme(result.switchThemeId)
    }

    val outputLines =
      result.outputLines.map { (text, isErr) ->
        TerminalLine(
          id = lineIdCounter.getAndIncrement(),
          text = text,
          kind = if (isErr) TerminalLineKind.STDERR else TerminalLineKind.STDOUT,
        )
      }
    if (outputLines.isNotEmpty()) {
      appendLines(sessionId, outputLines)
    }

    updateSession(sessionId) { s ->
      val nextCwd = result.newCwd ?: s.cwd
      val shortDir =
        if (nextCwd == s.homeDir) "~" else File(nextCwd).name.ifBlank { "/" }
      s.copy(
        cwd = nextCwd,
        title = "sh-${s.index} ($shortDir)",
        envVars = result.updatedEnv ?: s.envVars,
        aliases = result.updatedAliases ?: s.aliases,
        lastExitCode = result.exitCode,
        activeEditor = result.openEditorFile ?: s.activeEditor,
      )
    }

    if (result.newCwd != null) {
      refreshWorkspaceFiles()
    }
  }

  private fun runSystemCommand(sessionId: String, command: String) {
    val session = _uiState.value.sessions.firstOrNull { it.id == sessionId } ?: return
    updateSession(sessionId) {
      it.copy(isRunning = true, runningCommandLabel = command.take(28))
    }

    val job =
      viewModelScope.launch {
        val exitCode =
          try {
            shellEngine.executeSystemCommand(
              sessionId = sessionId,
              rawCommand = command,
              session = session,
            ) { line, isErr ->
              appendLines(
                sessionId,
                listOf(
                  TerminalLine(
                    id = lineIdCounter.getAndIncrement(),
                    text = line,
                    kind = if (isErr) TerminalLineKind.STDERR else TerminalLineKind.STDOUT,
                  )
                ),
              )
            }
          } catch (e: Exception) {
            appendLines(
              sessionId,
              listOf(
                TerminalLine(
                  id = lineIdCounter.getAndIncrement(),
                  text = "sh: ${e.message ?: "Execution failed"}",
                  kind = TerminalLineKind.STDERR,
                )
              ),
            )
            127
          }

        updateSession(sessionId) {
          it.copy(isRunning = false, runningCommandLabel = "", lastExitCode = exitCode)
        }
        refreshWorkspaceFiles()
        runningJobs.remove(sessionId)
      }
    runningJobs[sessionId] = job
  }

  fun sendCtrlC() {
    val session = _uiState.value.activeSession ?: return
    if (session.isRunning) {
      runningJobs.remove(session.id)?.cancel()
      shellEngine.interruptProcess(session.id)
      appendLines(
        session.id,
        listOf(
          TerminalLine(
            id = lineIdCounter.getAndIncrement(),
            text = "^C",
            kind = TerminalLineKind.SYSTEM,
          )
        ),
      )
      updateSession(session.id) {
        it.copy(
          isRunning = false,
          runningCommandLabel = "",
          lastExitCode = 130,
          ctrlSticky = false,
        )
      }
    } else {
      val promptPath = shellEngine.formatPromptPath(session.cwd, session.homeDir)
      appendLines(
        session.id,
        listOf(
          TerminalLine(
            id = lineIdCounter.getAndIncrement(),
            text = "${session.commandInput}^C",
            kind = TerminalLineKind.COMMAND,
            promptUserHost = "${session.user}@${session.hostname}",
            promptPath = promptPath,
            promptSymbol = "$",
          )
        ),
      )
      updateSession(session.id) {
        it.copy(commandInput = "", ctrlSticky = false, lastExitCode = 130)
      }
    }
  }

  fun insertSymbolText(symbol: String) {
    val session = _uiState.value.activeSession ?: return
    if (session.ctrlSticky && symbol.length == 1) {
      if (handleCtrlShortcut(session, symbol[0])) return
    }
    updateSession(session.id) {
      it.copy(
        commandInput = it.commandInput + symbol,
        ctrlSticky = false,
        altSticky = false,
      )
    }
  }

  fun handleExtraKey(key: ExtraKeyType) {
    val session = _uiState.value.activeSession ?: return
    when (key) {
      ExtraKeyType.CTRL ->
        updateSession(session.id) { it.copy(ctrlSticky = !it.ctrlSticky, altSticky = false) }
      ExtraKeyType.ALT ->
        updateSession(session.id) { it.copy(altSticky = !it.altSticky, ctrlSticky = false) }
      ExtraKeyType.TAB -> performTabAutocomplete()
      ExtraKeyType.UP -> navigateHistory(-1)
      ExtraKeyType.DOWN -> navigateHistory(1)
      ExtraKeyType.ESC ->
        updateSession(session.id) { it.copy(ctrlSticky = false, altSticky = false) }
      ExtraKeyType.HOME -> Unit
      ExtraKeyType.END -> Unit
      ExtraKeyType.LEFT -> Unit
      ExtraKeyType.RIGHT -> Unit
    }
  }

  fun navigateHistory(direction: Int) {
    val session = _uiState.value.activeSession ?: return
    val history = session.commandHistory
    if (history.isEmpty()) return

    val currentCursor = session.historyCursor
    if (direction < 0) {
      // Go back in history
      val nextCursor =
        if (currentCursor == -1) history.lastIndex else (currentCursor - 1).coerceAtLeast(0)
      val draft = if (currentCursor == -1) session.commandInput else session.draftBeforeHistory
      updateSession(session.id) {
        it.copy(
          commandInput = history[nextCursor],
          historyCursor = nextCursor,
          draftBeforeHistory = draft,
        )
      }
    } else {
      // Go forward in history
      if (currentCursor == -1) return
      if (currentCursor >= history.lastIndex) {
        updateSession(session.id) {
          it.copy(
            commandInput = it.draftBeforeHistory,
            historyCursor = -1,
            draftBeforeHistory = "",
          )
        }
      } else {
        val nextCursor = currentCursor + 1
        updateSession(session.id) {
          it.copy(commandInput = history[nextCursor], historyCursor = nextCursor)
        }
      }
    }
  }

  fun performTabAutocomplete() {
    val session = _uiState.value.activeSession ?: return
    if (session.commandInput.isBlank()) return
    val result = shellEngine.autocomplete(session.commandInput, session)
    if (result.completedInput != session.commandInput) {
      updateSession(session.id) { it.copy(commandInput = result.completedInput) }
    }
    if (result.candidates.size > 1) {
      val preview = result.candidates.take(24).joinToString("   ")
      val suffix = if (result.candidates.size > 24) "  (+${result.candidates.size - 24} more)" else ""
      appendLines(
        session.id,
        listOf(
          TerminalLine(
            id = lineIdCounter.getAndIncrement(),
            text = "\u001B[36m$preview$suffix\u001B[0m",
            kind = TerminalLineKind.SYSTEM,
          )
        ),
      )
    }
  }

  fun runSnippet(command: String, executeImmediately: Boolean) {
    val session = _uiState.value.activeSession ?: return
    _uiState.update { it.copy(showSnippetsSheet = false) }
    updateSession(session.id) { it.copy(commandInput = command) }
    if (executeImmediately && !session.isRunning) {
      submitCommand()
    }
  }

  fun refreshWorkspaceFiles() {
    val session = _uiState.value.activeSession ?: return
    val files = shellEngine.listDirectory(session.cwd)
    _uiState.update { it.copy(workspaceFiles = files) }
  }

  fun openWorkspaceDirectory(path: String) {
    val session = _uiState.value.activeSession ?: return
    if (session.isRunning) return
    val target = File(path).canonicalFile
    if (!target.exists() || !target.isDirectory) return
    val newEnv = session.envVars.toMutableMap().apply {
      put("OLDPWD", session.cwd)
      put("PWD", target.absolutePath)
    }
    val shortDir = if (target.absolutePath == session.homeDir) "~" else target.name.ifBlank { "/" }
    updateSession(session.id) {
      it.copy(
        cwd = target.absolutePath,
        title = "sh-${it.index} ($shortDir)",
        envVars = newEnv,
      )
    }
    _uiState.update { it.copy(workspaceFiles = shellEngine.listDirectory(target.absolutePath)) }
  }

  fun navigateWorkspaceUp() {
    val session = _uiState.value.activeSession ?: return
    val parent = File(session.cwd).parentFile ?: return
    openWorkspaceDirectory(parent.absolutePath)
  }

  fun openFileInEditor(path: String) {
    val session = _uiState.value.activeSession ?: return
    val file = File(path)
    if (file.isDirectory) {
      openWorkspaceDirectory(file.absolutePath)
      return
    }
    val exists = file.exists()
    val content = if (exists) runCatching { file.readText() }.getOrDefault("") else ""
    _uiState.update { it.copy(showFilesSheet = false) }
    updateSession(session.id) {
      it.copy(
        activeEditor =
          EditorFileState(
            filePath = file.absolutePath,
            fileName = file.name,
            content = content,
            originalContent = content,
            isNewFile = !exists,
          )
      )
    }
  }

  fun createAndEditFile(fileName: String) {
    val session = _uiState.value.activeSession ?: return
    val sanitized = fileName.trim()
    if (sanitized.isEmpty()) return
    val target = File(session.cwd, sanitized)
    openFileInEditor(target.absolutePath)
  }

  fun updateEditorContent(newContent: String) {
    val session = _uiState.value.activeSession ?: return
    val editor = session.activeEditor ?: return
    updateSession(session.id) { it.copy(activeEditor = editor.copy(content = newContent)) }
  }

  fun saveEditorFile() {
    val session = _uiState.value.activeSession ?: return
    val editor = session.activeEditor ?: return
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            val file = File(editor.filePath)
            file.parentFile?.mkdirs()
            file.writeText(editor.content)
            if (editor.fileName.endsWith(".sh")) {
              file.setExecutable(true)
            }
          }
        }
      if (result.isSuccess) {
        updateSession(session.id) {
          it.copy(
            activeEditor =
              editor.copy(originalContent = editor.content, isNewFile = false)
          )
        }
        refreshWorkspaceFiles()
        showStatus("Saved ${editor.fileName}")
      } else {
        showStatus("Failed to save: ${result.exceptionOrNull()?.message ?: "error"}")
      }
    }
  }

  fun closeEditor() {
    val session = _uiState.value.activeSession ?: return
    updateSession(session.id) { it.copy(activeEditor = null) }
  }

  fun clearCurrentTerminal() {
    val session = _uiState.value.activeSession ?: return
    updateSession(session.id) { it.copy(lines = emptyList()) }
  }

  fun resetWorkspace() {
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        WorkspaceInitializer.ensureHomeWorkspace(getApplication(), forceReset = true)
      }
      refreshWorkspaceFiles()
      showStatus("Restored default ~/scripts and ~/README.md")
    }
  }

  fun updateTheme(themeId: String) {
    viewModelScope.launch { prefsRepo.setThemeId(themeId) }
  }

  fun updateFontSize(sizeSp: Float) {
    viewModelScope.launch { prefsRepo.setFontSize(sizeSp) }
  }

  fun updateCursorStyle(style: CursorStyle) {
    viewModelScope.launch { prefsRepo.setCursorStyle(style) }
  }

  fun toggleWordWrap() {
    viewModelScope.launch { prefsRepo.setWordWrap(!_uiState.value.prefs.wordWrap) }
  }

  fun toggleTimestamps() {
    viewModelScope.launch { prefsRepo.setShowTimestamps(!_uiState.value.prefs.showTimestamps) }
  }

  fun toggleHapticFeedback() {
    viewModelScope.launch { prefsRepo.setHapticFeedback(!_uiState.value.prefs.hapticFeedback) }
  }

  fun setShowSnippetsSheet(show: Boolean) {
    _uiState.update { it.copy(showSnippetsSheet = show) }
  }

  fun setShowSettingsSheet(show: Boolean) {
    _uiState.update { it.copy(showSettingsSheet = show) }
  }

  fun setShowFilesSheet(show: Boolean) {
    if (show) refreshWorkspaceFiles()
    _uiState.update { it.copy(showFilesSheet = show) }
  }

  fun showStatus(message: String) {
    _uiState.update { it.copy(statusMessage = message) }
  }

  fun clearStatus() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  fun formatPromptPath(cwd: String, home: String): String =
    shellEngine.formatPromptPath(cwd, home)

  private fun appendLines(sessionId: String, newLines: List<TerminalLine>) {
    if (newLines.isEmpty()) return
    updateSession(sessionId) { s ->
      val combined = (s.lines + newLines).takeLast(2500)
      s.copy(lines = combined)
    }
  }

  private fun updateSession(
    sessionId: String,
    transform: (TerminalTabSession) -> TerminalTabSession,
  ) {
    _uiState.update { state ->
      val updated = state.sessions.map { if (it.id == sessionId) transform(it) else it }
      state.copy(sessions = updated)
    }
  }

  override fun onCleared() {
    super.onCleared()
    runningJobs.values.forEach { it.cancel() }
    _uiState.value.sessions.forEach { shellEngine.interruptProcess(it.id) }
  }
}
