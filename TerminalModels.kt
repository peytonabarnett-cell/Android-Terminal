package com.example.terminal

enum class CursorStyle(val label: String) {
  BLOCK("Block"),
  BAR("Bar"),
  UNDERLINE("Underline"),
}

enum class TerminalLineKind {
  BANNER,
  COMMAND,
  STDOUT,
  STDERR,
  SYSTEM,
}

data class TerminalLine(
  val id: Long,
  val text: String,
  val kind: TerminalLineKind = TerminalLineKind.STDOUT,
  val promptUserHost: String = "",
  val promptPath: String = "",
  val promptSymbol: String = "$",
  val exitCodeBadge: Int? = null,
  val timestampMillis: Long = System.currentTimeMillis(),
)

data class EditorFileState(
  val filePath: String,
  val fileName: String,
  val content: String,
  val originalContent: String,
  val isNewFile: Boolean,
)

data class TerminalTabSession(
  val id: String,
  val index: Int,
  val title: String,
  val cwd: String,
  val homeDir: String,
  val user: String,
  val hostname: String,
  val lines: List<TerminalLine>,
  val commandInput: String = "",
  val commandHistory: List<String> = emptyList(),
  val historyCursor: Int = -1,
  val draftBeforeHistory: String = "",
  val isRunning: Boolean = false,
  val runningCommandLabel: String = "",
  val lastExitCode: Int = 0,
  val envVars: Map<String, String> = emptyMap(),
  val aliases: Map<String, String> = emptyMap(),
  val ctrlSticky: Boolean = false,
  val altSticky: Boolean = false,
  val activeEditor: EditorFileState? = null,
)

data class WorkspaceFileItem(
  val name: String,
  val path: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val isExecutable: Boolean,
)

data class CommandSnippet(
  val id: String,
  val title: String,
  val command: String,
  val description: String,
  val category: String,
)
