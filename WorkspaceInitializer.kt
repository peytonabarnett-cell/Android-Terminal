package com.example.terminal

import android.content.Context
import java.io.File

object WorkspaceInitializer {

  fun ensureHomeWorkspace(context: Context, forceReset: Boolean = false): File {
    val homeDir = File(context.filesDir, "home")
    if (!homeDir.exists()) {
      homeDir.mkdirs()
    }

    val scriptsDir = File(homeDir, "scripts").apply { mkdirs() }
    val projectsDir = File(homeDir, "projects").apply { mkdirs() }
    val notesDir = File(homeDir, "notes").apply { mkdirs() }

    val readmeFile = File(homeDir, "README.md")
    if (forceReset || !readmeFile.exists()) {
      readmeFile.writeText(
        """
        # Android Terminal Workspace
        
        Welcome to your local Linux shell environment on Android.
        Home directory: ${homeDir.absolutePath}
        
        Quick Commands:
          neofetch            Show device & kernel telemetry
          help                Built-in shell reference
          ls -la              Inspect files in current directory
          nano notes/todo.txt Edit a file with built-in nano editor
          sh scripts/hello.sh Run a shell script
        """.trimIndent() + "\n"
      )
    }

    val helloScript = File(scriptsDir, "hello.sh")
    if (forceReset || !helloScript.exists()) {
      helloScript.writeText(
        """
        #!/system/bin/sh
        echo "\033[1;32m[Android Terminal]\033[0m Running on $(uname -s) $(uname -m)"
        echo "Kernel: $(uname -r)"
        echo "User:   $(id -un 2>/dev/null || whoami)"
        echo "Date:   $(date)"
        """.trimIndent() + "\n"
      )
      helloScript.setExecutable(true)
    }

    val sysReportScript = File(scriptsDir, "sysreport.sh")
    if (forceReset || !sysReportScript.exists()) {
      sysReportScript.writeText(
        """
        #!/system/bin/sh
        echo "\033[1;36m=== System Telemetry ===\033[0m"
        uname -a
        echo "\033[1;36m=== Uptime ===\033[0m"
        uptime
        echo "\033[1;36m=== Storage ===\033[0m"
        df -h "${homeDir.absolutePath}" 2>/dev/null || df -h
        """.trimIndent() + "\n"
      )
      sysReportScript.setExecutable(true)
    }

    val todoFile = File(notesDir, "todo.txt")
    if (forceReset || !todoFile.exists()) {
      todoFile.writeText(
        """
        1. Run `neofetch` to inspect Android Linux kernel info
        2. Explore `~/scripts/hello.sh` or edit with `nano`
        3. Try pipes like `ls -la | grep scripts`
        """.trimIndent() + "\n"
      )
    }

    val sampleProject = File(projectsDir, "welcome.txt")
    if (forceReset || !sampleProject.exists()) {
      sampleProject.writeText("Sample workspace folder for your scripts and experiments.\n")
    }

    return homeDir
  }

  val curatedSnippets: List<CommandSnippet> =
    listOf(
      CommandSnippet(
        id = "neofetch",
        title = "System Overview",
        command = "neofetch",
        description = "Display Android OS, Linux kernel, CPU, RAM, and storage info",
        category = "System",
      ),
      CommandSnippet(
        id = "uname",
        title = "Kernel & Architecture",
        command = "uname -a",
        description = "Print full Linux kernel release, node name, and CPU arch",
        category = "System",
      ),
      CommandSnippet(
        id = "meminfo",
        title = "Memory Breakdown",
        command = "head -n 12 /proc/meminfo",
        description = "Read live kernel memory statistics from /proc/meminfo",
        category = "System",
      ),
      CommandSnippet(
        id = "cpuinfo",
        title = "CPU Hardware Info",
        command = "grep -E 'Processor|Hardware|model name|processor' /proc/cpuinfo | head -n 16",
        description = "Inspect processor cores and hardware architecture",
        category = "System",
      ),
      CommandSnippet(
        id = "ls_la",
        title = "List All Files",
        command = "ls -la",
        description = "Show permissions, sizes, and hidden dotfiles in current directory",
        category = "Files",
      ),
      CommandSnippet(
        id = "df_h",
        title = "Disk Usage",
        command = "df -h .",
        description = "Check available filesystem capacity for workspace",
        category = "Files",
      ),
      CommandSnippet(
        id = "find_home",
        title = "Find Workspace Files",
        command = "find ~ -maxdepth 3",
        description = "Recursively list directories and scripts under ~",
        category = "Files",
      ),
      CommandSnippet(
        id = "nano_readme",
        title = "Edit README.md",
        command = "nano ~/README.md",
        description = "Open ~/README.md in the built-in nano file editor",
        category = "Files",
      ),
      CommandSnippet(
        id = "ps_list",
        title = "Active Processes",
        command = "ps -A | head -n 20",
        description = "Show running processes visible in current Linux namespace",
        category = "Processes",
      ),
      CommandSnippet(
        id = "uptime",
        title = "Uptime & Load",
        command = "uptime",
        description = "Show device uptime and system load averages",
        category = "Processes",
      ),
      CommandSnippet(
        id = "env_vars",
        title = "Environment Variables",
        command = "env | sort",
        description = "Print exported shell environment variables sorted alphabetically",
        category = "Shell",
      ),
      CommandSnippet(
        id = "run_hello",
        title = "Run Hello Script",
        command = "sh ~/scripts/hello.sh",
        description = "Execute the bundled ANSI color shell script",
        category = "Shell",
      ),
      CommandSnippet(
        id = "ansi_demo",
        title = "ANSI Color Test",
        command = "printf '\\033[31mRED \\033[32mGREEN \\033[33mYELLOW \\033[34mBLUE \\033[35mMAGENTA \\033[36mCYAN\\033[0m\\n'",
        description = "Verify ANSI escape sequence color rendering",
        category = "Shell",
      ),
      CommandSnippet(
        id = "net_if",
        title = "Network Interfaces",
        command = "ip -brief addr 2>/dev/null || ifconfig 2>/dev/null || cat /proc/net/dev",
        description = "Inspect network interface addresses and packet counters",
        category = "Network",
      ),
    )
}
