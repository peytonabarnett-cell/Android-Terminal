package com.example.terminal

import android.os.Build
import android.os.StatFs
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BuiltinResult {
  data object NotHandled : BuiltinResult

  data class Handled(
    val outputLines: List<Pair<String, Boolean>> = emptyList(),
    val exitCode: Int = 0,
    val newCwd: String? = null,
    val updatedEnv: Map<String, String>? = null,
    val updatedAliases: Map<String, String>? = null,
    val clearTerminal: Boolean = false,
    val closeTab: Boolean = false,
    val openEditorFile: EditorFileState? = null,
    val switchThemeId: String? = null,
  ) : BuiltinResult
}

data class AutocompleteResult(
  val completedInput: String,
  val candidates: List<String> = emptyList(),
)

class ShellEngine {

  private val runningProcesses = ConcurrentHashMap<String, Process>()

  fun createDefaultEnv(homeDir: File): Map<String, String> {
    val systemPath = System.getenv("PATH") ?: "/system/bin:/system/xbin:/vendor/bin"
    val scriptsPath = File(homeDir, "scripts").absolutePath
    return linkedMapOf(
      "HOME" to homeDir.absolutePath,
      "PWD" to homeDir.absolutePath,
      "OLDPWD" to homeDir.absolutePath,
      "USER" to detectUserName(),
      "HOSTNAME" to detectHostName(),
      "SHELL" to "/system/bin/sh",
      "TERM" to "xterm-256color",
      "COLORTERM" to "truecolor",
      "LANG" to "en_US.UTF-8",
      "PATH" to "$scriptsPath:$systemPath",
    )
  }

  fun createDefaultAliases(): Map<String, String> =
    linkedMapOf(
      "ll" to "ls -la",
      "la" to "ls -A",
      "l" to "ls -CF",
      "cls" to "clear",
      ".." to "cd ..",
      "..." to "cd ../..",
    )

  fun detectUserName(): String {
    val envUser = System.getenv("USER")
    if (!envUser.isNullOrBlank()) return envUser
    return runCatching {
      val uid = android.os.Process.myUid()
      val appId = uid % 100000
      val userId = uid / 100000
      if (appId >= 10000) "u${userId}_a${appId - 10000}" else "shell"
    }.getOrDefault("shell")
  }

  fun detectHostName(): String {
    val device = Build.DEVICE?.replace(Regex("[^a-zA-Z0-9_-]"), "")?.lowercase(Locale.ROOT)
    return if (!device.isNullOrBlank()) device else "android"
  }

  fun formatPromptPath(cwd: String, homeDir: String): String =
    when {
      cwd == homeDir -> "~"
      cwd.startsWith("$homeDir/") -> "~" + cwd.removePrefix(homeDir)
      else -> cwd
    }

  fun buildStartupBanner(homeDir: File): List<TerminalLine> {
    val kernel = System.getProperty("os.version") ?: "Linux"
    val arch = Build.SUPPORTED_ABIS.firstOrNull() ?: (System.getProperty("os.arch") ?: "arm64")
    val bannerText =
      "\u001B[1;32mAndroid Terminal\u001B[0m \u001B[90m•\u001B[0m Linux $kernel ($arch)\n" +
        "\u001B[90mHome:\u001B[0m \u001B[36m${homeDir.absolutePath}\u001B[0m\n" +
        "\u001B[90mType \u001B[33mhelp\u001B[90m for built-ins, \u001B[33mneofetch\u001B[90m for system info, or \u001B[33mnano <file>\u001B[90m to edit.\u001B[0m"
    return listOf(
      TerminalLine(
        id = System.nanoTime(),
        text = bannerText,
        kind = TerminalLineKind.BANNER,
      )
    )
  }

  fun tryHandleBuiltin(rawCommand: String, session: TerminalTabSession): BuiltinResult {
    val trimmed = rawCommand.trim()
    if (trimmed.isEmpty()) return BuiltinResult.Handled()

    // Expand leading alias if it's a single simple command
    val expanded = expandAliasIfSimple(trimmed, session.aliases)

    // Compound shell commands go directly to /system/bin/sh
    if (containsShellOperators(expanded)) {
      return BuiltinResult.NotHandled
    }

    val tokens = tokenizeArgs(expanded)
    if (tokens.isEmpty()) return BuiltinResult.Handled()

    return when (tokens[0]) {
      "clear",
      "cls" -> BuiltinResult.Handled(clearTerminal = true)

      "exit",
      "logout" -> BuiltinResult.Handled(closeTab = true)

      "pwd" -> BuiltinResult.Handled(outputLines = listOf(session.cwd to false))

      "cd" -> handleCd(tokens.drop(1), session)

      "export" -> handleExport(tokens.drop(1), session)

      "unset" -> handleUnset(tokens.drop(1), session)

      "alias" -> handleAlias(tokens.drop(1), session)

      "unalias" -> handleUnalias(tokens.drop(1), session)

      "history" -> {
        val lines =
          session.commandHistory.mapIndexed { idx, cmd ->
            String.format(Locale.US, "%4d  %s", idx + 1, cmd) to false
          }
        BuiltinResult.Handled(outputLines = lines)
      }

      "help" -> BuiltinResult.Handled(outputLines = listOf(buildHelpText() to false))

      "neofetch",
      "sysinfo" -> BuiltinResult.Handled(outputLines = listOf(buildNeofetchText(session) to false))

      "nano",
      "edit",
      "vi" -> handleNano(tokens.drop(1), session)

      "theme" -> handleThemeCommand(tokens.drop(1))

      else -> BuiltinResult.NotHandled
    }
  }

  suspend fun executeSystemCommand(
    sessionId: String,
    rawCommand: String,
    session: TerminalTabSession,
    onOutputLine: (line: String, isError: Boolean) -> Unit,
  ): Int =
    withContext(Dispatchers.IO) {
      val expanded = expandAliasIfSimple(rawCommand.trim(), session.aliases)
      val pb = ProcessBuilder("/system/bin/sh", "-c", expanded)
      val cwdFile = File(session.cwd)
      if (cwdFile.exists() && cwdFile.isDirectory) {
        pb.directory(cwdFile)
      } else {
        pb.directory(File(session.homeDir))
      }
      val env = pb.environment()
      session.envVars.forEach { (k, v) -> env[k] = v }
      env["PWD"] = session.cwd

      val process = pb.start()
      runningProcesses[sessionId] = process

      try {
        coroutineScope {
          val stdoutJob = async {
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
              var line: String?
              while (reader.readLine().also { line = it } != null) {
                onOutputLine(line ?: "", false)
              }
            }
          }
          val stderrJob = async {
            BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
              var line: String?
              while (reader.readLine().also { line = it } != null) {
                onOutputLine(line ?: "", true)
              }
            }
          }
          stdoutJob.await()
          stderrJob.await()
        }
        process.waitFor()
      } catch (_: InterruptedException) {
        process.destroyForcibly()
        130
      } finally {
        runningProcesses.remove(sessionId)
      }
    }

  fun sendInputToRunningProcess(sessionId: String, inputLine: String): Boolean {
    val process = runningProcesses[sessionId] ?: return false
    return try {
      val os = process.outputStream
      os.write((inputLine + "\n").toByteArray(Charsets.UTF_8))
      os.flush()
      true
    } catch (_: Exception) {
      false
    }
  }

  fun interruptProcess(sessionId: String): Boolean {
    val process = runningProcesses[sessionId] ?: return false
    return try {
      process.destroy()
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && process.isAlive) {
        process.destroyForcibly()
      }
      runningProcesses.remove(sessionId)
      true
    } catch (_: Exception) {
      false
    }
  }

  fun listDirectory(path: String): List<WorkspaceFileItem> {
    val dir = File(path)
    if (!dir.exists() || !dir.isDirectory) return emptyList()
    val children = dir.listFiles() ?: return emptyList()
    return children
      .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase(Locale.ROOT) }))
      .map { file ->
        WorkspaceFileItem(
          name = file.name,
          path = file.absolutePath,
          isDirectory = file.isDirectory,
          sizeBytes = if (file.isFile) file.length() else 0L,
          isExecutable = file.canExecute(),
        )
      }
  }

  fun autocomplete(input: String, session: TerminalTabSession): AutocompleteResult {
    if (input.isEmpty()) return AutocompleteResult(input)
    val lastSpace = input.lastIndexOf(' ')
    val isFirstToken = lastSpace == -1
    val prefix = if (isFirstToken) input else input.substring(lastSpace + 1)
    val head = if (isFirstToken) "" else input.substring(0, lastSpace + 1)

    val matches: List<String> =
      if (isFirstToken && !prefix.contains('/') && !prefix.startsWith("~")) {
        val builtins =
          listOf(
            "alias",
            "cat",
            "cd",
            "chmod",
            "clear",
            "cp",
            "date",
            "df",
            "echo",
            "env",
            "exit",
            "export",
            "find",
            "grep",
            "head",
            "help",
            "history",
            "id",
            "ls",
            "mkdir",
            "mv",
            "nano",
            "neofetch",
            "ping",
            "ps",
            "pwd",
            "rm",
            "sh",
            "sysinfo",
            "tail",
            "theme",
            "touch",
            "uname",
            "uptime",
            "wc",
            "which",
            "whoami",
          )
        val pathExecs =
          (session.envVars["PATH"] ?: "/system/bin")
            .split(':')
            .flatMap { dirPath ->
              File(dirPath).listFiles()?.mapNotNull { f ->
                if (f.isFile && f.canExecute()) f.name else null
              } ?: emptyList()
            }
        (builtins + session.aliases.keys + pathExecs)
          .distinct()
          .filter { it.startsWith(prefix) }
          .sorted()
      } else {
        val expandedPrefix =
          when {
            prefix == "~" -> session.homeDir + "/"
            prefix.startsWith("~/") -> session.homeDir + "/" + prefix.removePrefix("~/")
            else -> prefix
          }
        val slashIdx = expandedPrefix.lastIndexOf('/')
        val searchDir: File
        val filePrefix: String
        val displayDirPrefix: String
        if (slashIdx >= 0) {
          val dirPart = expandedPrefix.substring(0, slashIdx + 1)
          filePrefix = expandedPrefix.substring(slashIdx + 1)
          searchDir =
            if (dirPart.startsWith("/")) File(dirPart) else File(session.cwd, dirPart)
          val origSlash = prefix.lastIndexOf('/')
          displayDirPrefix = if (origSlash >= 0) prefix.substring(0, origSlash + 1) else ""
        } else {
          searchDir = File(session.cwd)
          filePrefix = prefix
          displayDirPrefix = ""
        }

        val entries =
          searchDir
            .listFiles()
            ?.filter { it.name.startsWith(filePrefix) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?: emptyList()

        entries.map { f ->
          val suffix = if (f.isDirectory) "/" else ""
          "$displayDirPrefix${f.name}$suffix"
        }
      }

    if (matches.isEmpty()) return AutocompleteResult(input)
    if (matches.size == 1) {
      val single = matches.first()
      val trailingSpace = if (single.endsWith("/")) "" else " "
      return AutocompleteResult(completedInput = "$head$single$trailingSpace")
    }
    val lcp = longestCommonPrefix(matches)
    val completed = if (lcp.length > prefix.length) "$head$lcp" else input
    return AutocompleteResult(completedInput = completed, candidates = matches)
  }

  private fun longestCommonPrefix(strings: List<String>): String {
    if (strings.isEmpty()) return ""
    var prefix = strings.first()
    for (s in strings.drop(1)) {
      var i = 0
      while (i < prefix.length && i < s.length && prefix[i] == s[i]) i++
      prefix = prefix.substring(0, i)
      if (prefix.isEmpty()) break
    }
    return prefix
  }

  private fun handleCd(args: List<String>, session: TerminalTabSession): BuiltinResult {
    val targetArg = args.firstOrNull() ?: session.homeDir
    val resolvedPath =
      when (targetArg) {
        "-" -> session.envVars["OLDPWD"] ?: session.homeDir
        "~" -> session.homeDir
        else -> resolvePath(targetArg, session.cwd, session.homeDir)
      }
    val targetFile = File(resolvedPath).canonicalFile
    if (!targetFile.exists()) {
      return BuiltinResult.Handled(
        outputLines = listOf("cd: $targetArg: No such file or directory" to true),
        exitCode = 1,
      )
    }
    if (!targetFile.isDirectory) {
      return BuiltinResult.Handled(
        outputLines = listOf("cd: $targetArg: Not a directory" to true),
        exitCode = 1,
      )
    }
    val newEnv = session.envVars.toMutableMap()
    newEnv["OLDPWD"] = session.cwd
    newEnv["PWD"] = targetFile.absolutePath
    return BuiltinResult.Handled(
      newCwd = targetFile.absolutePath,
      updatedEnv = newEnv,
      exitCode = 0,
    )
  }

  private fun handleExport(args: List<String>, session: TerminalTabSession): BuiltinResult {
    if (args.isEmpty()) {
      val lines =
        session.envVars.entries.sortedBy { it.key }.map { (k, v) -> "declare -x $k=\"$v\"" to false }
      return BuiltinResult.Handled(outputLines = lines)
    }
    val newEnv = session.envVars.toMutableMap()
    for (arg in args) {
      val eq = arg.indexOf('=')
      if (eq > 0) {
        val key = arg.substring(0, eq).trim()
        val value = arg.substring(eq + 1).trim().removeSurrounding("\"").removeSurrounding("'")
        newEnv[key] = value
      }
    }
    return BuiltinResult.Handled(updatedEnv = newEnv)
  }

  private fun handleUnset(args: List<String>, session: TerminalTabSession): BuiltinResult {
    val newEnv = session.envVars.toMutableMap()
    args.forEach { newEnv.remove(it) }
    return BuiltinResult.Handled(updatedEnv = newEnv)
  }

  private fun handleAlias(args: List<String>, session: TerminalTabSession): BuiltinResult {
    if (args.isEmpty()) {
      val lines =
        session.aliases.entries.sortedBy { it.key }.map { (k, v) -> "alias $k='$v'" to false }
      return BuiltinResult.Handled(outputLines = lines)
    }
    val joined = args.joinToString(" ")
    val eq = joined.indexOf('=')
    if (eq <= 0) {
      val existing = session.aliases[joined]
      return if (existing != null) {
        BuiltinResult.Handled(outputLines = listOf("alias $joined='$existing'" to false))
      } else {
        BuiltinResult.Handled(
          outputLines = listOf("alias: $joined: not found" to true),
          exitCode = 1,
        )
      }
    }
    val key = joined.substring(0, eq).trim()
    val value = joined.substring(eq + 1).trim().removeSurrounding("'").removeSurrounding("\"")
    val updated = session.aliases.toMutableMap().apply { put(key, value) }
    return BuiltinResult.Handled(updatedAliases = updated)
  }

  private fun handleUnalias(args: List<String>, session: TerminalTabSession): BuiltinResult {
    val updated = session.aliases.toMutableMap()
    args.forEach { updated.remove(it) }
    return BuiltinResult.Handled(updatedAliases = updated)
  }

  private fun handleNano(args: List<String>, session: TerminalTabSession): BuiltinResult {
    val targetArg = args.firstOrNull()
    if (targetArg.isNullOrBlank()) {
      val untitled = File(session.cwd, "untitled.txt")
      return BuiltinResult.Handled(
        openEditorFile =
          EditorFileState(
            filePath = untitled.absolutePath,
            fileName = untitled.name,
            content = "",
            originalContent = "",
            isNewFile = true,
          )
      )
    }
    val targetFile = File(resolvePath(targetArg, session.cwd, session.homeDir)).canonicalFile
    if (targetFile.isDirectory) {
      return BuiltinResult.Handled(
        outputLines = listOf("nano: ${targetFile.name}: Is a directory" to true),
        exitCode = 1,
      )
    }
    val exists = targetFile.exists()
    val content =
      if (exists) {
        runCatching { targetFile.readText() }.getOrElse {
          return BuiltinResult.Handled(
            outputLines = listOf("nano: ${it.message ?: "Cannot read file"}" to true),
            exitCode = 1,
          )
        }
      } else {
        ""
      }
    return BuiltinResult.Handled(
      openEditorFile =
        EditorFileState(
          filePath = targetFile.absolutePath,
          fileName = targetFile.name,
          content = content,
          originalContent = content,
          isNewFile = !exists,
        )
    )
  }

  private fun handleThemeCommand(args: List<String>): BuiltinResult {
    val requested = args.firstOrNull()?.lowercase(Locale.ROOT)
    val available = listOf("obsidian", "dracula", "nord", "tokyo", "gruvbox", "amber")
    if (requested == null || requested == "list") {
      val msg =
        "\u001B[1;36mAvailable Themes:\u001B[0m ${available.joinToString(", ")}\n" +
          "Usage: \u001B[33mtheme <name>\u001B[0m"
      return BuiltinResult.Handled(outputLines = listOf(msg to false))
    }
    if (requested !in available) {
      return BuiltinResult.Handled(
        outputLines =
          listOf("theme: unknown '$requested'. Available: ${available.joinToString(", ")}" to true),
        exitCode = 1,
      )
    }
    return BuiltinResult.Handled(
      outputLines = listOf("\u001B[32mSwitched terminal theme to '$requested'\u001B[0m" to false),
      switchThemeId = requested,
    )
  }

  private fun buildHelpText(): String =
    """
    |${"\u001B[1;32m"}Android Terminal — Shell Reference${"\u001B[0m"}
    |
    |${"\u001B[1;36m"}Built-in Commands:${"\u001B[0m"}
    |  ${"\u001B[33m"}cd <dir>${"\u001B[0m"}        Change working directory (~, -, .. supported)
    |  ${"\u001B[33m"}pwd${"\u001B[0m"}             Print current working directory
    |  ${"\u001B[33m"}nano <file>${"\u001B[0m"}     Open built-in file & script editor
    |  ${"\u001B[33m"}neofetch${"\u001B[0m"}        Show device, Linux kernel, memory & disk info
    |  ${"\u001B[33m"}export K=V${"\u001B[0m"}      Set environment variable for this tab
    |  ${"\u001B[33m"}alias k='cmd'${"\u001B[0m"}   Define or list command aliases
    |  ${"\u001B[33m"}theme <id>${"\u001B[0m"}      Switch theme (obsidian, dracula, nord, tokyo, gruvbox, amber)
    |  ${"\u001B[33m"}history${"\u001B[0m"}         Display command history
    |  ${"\u001B[33m"}clear${"\u001B[0m"}           Clear terminal output buffer
    |  ${"\u001B[33m"}exit${"\u001B[0m"}            Close active tab
    |
    |${"\u001B[1;36m"}Shortcuts & Extra Keys:${"\u001B[0m"}
    |  TAB    Autocomplete commands and file paths
    |  ▲ / ▼  Browse command history
    |  CTRL+C Interrupt running process
    |  CTRL+L Clear terminal screen
    """.trimMargin()

  private fun buildNeofetchText(session: TerminalTabSession): String {
    val kernel = System.getProperty("os.version") ?: "unknown"
    val arch = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
    val cores = Runtime.getRuntime().availableProcessors()
    val memInfo = readMemInfoSummary()
    val storage = readStorageSummary(session.homeDir)
    val uptime = readUptimeSummary()

    val g = "\u001B[1;32m"
    val c = "\u001B[1;36m"
    val y = "\u001B[33m"
    val r = "\u001B[0m"
    val m = "\u001B[90m"

    return """
      |${g}    .--.      ${c}${session.user}@${session.hostname}${r}
      |${g}   |o_o |     ${m}------------------------${r}
      |${g}   |:_/ |     ${y}OS:${r} Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
      |${g}  //   \ \    ${y}Device:${r} ${Build.MANUFACTURER} ${Build.MODEL}
      |${g} (|     | )   ${y}Kernel:${r} Linux $kernel
      |${g}/'\_   _/`\   ${y}Arch:${r} $arch ($cores cores)
      |${g}\___)=(___/   ${y}Shell:${r} /system/bin/sh
      |              ${y}Uptime:${r} $uptime
      |              ${y}Memory:${r} $memInfo
      |              ${y}Disk:${r} $storage
      |              ${y}Home:${r} ${session.homeDir}
    """.trimMargin()
  }

  private fun readMemInfoSummary(): String =
    runCatching {
      val lines = File("/proc/meminfo").readLines().take(6)
      var totalKb = 0L
      var availKb = 0L
      for (line in lines) {
        if (line.startsWith("MemTotal:")) {
          totalKb = line.filter { it.isDigit() }.toLongOrNull() ?: 0L
        } else if (line.startsWith("MemAvailable:")) {
          availKb = line.filter { it.isDigit() }.toLongOrNull() ?: 0L
        }
      }
      if (totalKb > 0) {
        val usedMb = (totalKb - availKb) / 1024
        val totalMb = totalKb / 1024
        "${usedMb} MiB / ${totalMb} MiB"
      } else {
        "N/A"
      }
    }.getOrDefault("N/A")

  private fun readStorageSummary(path: String): String =
    runCatching {
      val stat = StatFs(path)
      val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
      val availGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
      val usedGb = totalGb - availGb
      String.format(Locale.US, "%.1f GiB / %.1f GiB", usedGb, totalGb)
    }.getOrDefault("N/A")

  private fun readUptimeSummary(): String =
    runCatching {
      val raw = File("/proc/uptime").readText().trim().split(" ").firstOrNull() ?: return "N/A"
      val totalSec = raw.toDoubleOrNull()?.toLong() ?: return "N/A"
      val hours = totalSec / 3600
      val mins = (totalSec % 3600) / 60
      if (hours > 0) "${hours}h ${mins}m" else "${mins}m ${totalSec % 60}s"
    }.getOrDefault("N/A")

  private fun expandAliasIfSimple(cmd: String, aliases: Map<String, String>): String {
    val firstSpace = cmd.indexOf(' ')
    val head = if (firstSpace == -1) cmd else cmd.substring(0, firstSpace)
    val rest = if (firstSpace == -1) "" else cmd.substring(firstSpace)
    val aliasTarget = aliases[head] ?: return cmd
    return aliasTarget + rest
  }

  private fun containsShellOperators(cmd: String): Boolean {
    var inSingle = false
    var inDouble = false
    var i = 0
    while (i < cmd.length) {
      val ch = cmd[i]
      if (ch == '\\' && !inSingle) {
        i += 2
        continue
      }
      if (ch == '\'' && !inDouble) inSingle = !inSingle
      else if (ch == '"' && !inSingle) inDouble = !inDouble
      else if (!inSingle && !inDouble) {
        if (ch == '|' || ch == ';' || ch == '&' || ch == '>' || ch == '<' || ch == '`') {
          return true
        }
        if (ch == '$' && i + 1 < cmd.length && cmd[i + 1] == '(') return true
      }
      i++
    }
    return false
  }

  fun resolvePath(rawPath: String, cwd: String, homeDir: String): String {
    val expanded =
      when {
        rawPath == "~" -> homeDir
        rawPath.startsWith("~/") -> homeDir + "/" + rawPath.removePrefix("~/")
        else -> rawPath
      }
    return if (expanded.startsWith("/")) expanded else "$cwd/$expanded"
  }

  private fun tokenizeArgs(cmd: String): List<String> {
    val tokens = mutableListOf<String>()
    val current = StringBuilder()
    var inSingle = false
    var inDouble = false
    var i = 0
    while (i < cmd.length) {
      val ch = cmd[i]
      if (ch == '\\' && !inSingle && i + 1 < cmd.length) {
        current.append(cmd[i + 1])
        i += 2
        continue
      }
      if (ch == '\'' && !inDouble) {
        inSingle = !inSingle
      } else if (ch == '"' && !inSingle) {
        inDouble = !inDouble
      } else if (ch.isWhitespace() && !inSingle && !inDouble) {
        if (current.isNotEmpty()) {
          tokens.add(current.toString())
          current.clear()
        }
      } else {
        current.append(ch)
      }
      i++
    }
    if (current.isNotEmpty()) tokens.add(current.toString())
    return tokens
  }
}
