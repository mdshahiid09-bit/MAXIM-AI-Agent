package com.maxim.jarvis.feature.terminal

/**
 * Risk classification assigned to a shell command prior to execution.
 */
enum class CommandRiskLevel(val label: String) {
    SAFE("SAFE"),
    CAUTION("CAUTION"),
    DANGEROUS("DANGEROUS"),
}

/**
 * Result of classifying a shell command for safety and confirmation requirements.
 */
data class CommandRiskAssessment(
    val level: CommandRiskLevel,
    val reason: String,
    val matchedRules: List<String> = emptyList(),
    val isAiSuggested: Boolean = false,
) {
    val requiresConfirmation: Boolean
        get() = isAiSuggested || level == CommandRiskLevel.CAUTION || level == CommandRiskLevel.DANGEROUS
}

/**
 * Classifies shell commands into [CommandRiskLevel.SAFE], [CommandRiskLevel.CAUTION], or
 * [CommandRiskLevel.DANGEROUS]. Any `CAUTION`, `DANGEROUS`, or AI-suggested command requires
 * explicit user confirmation before execution.
 */
class CommandRiskClassifier {

    private data class RiskRule(
        val id: String,
        val pattern: Regex,
        val reason: String,
    )

    private val dangerousRules = listOf(
        RiskRule(
            id = "recursive_force_delete",
            pattern = Regex("""\brm\s+.*(-[a-zA-Z]*[rf][a-zA-Z]*\s+.*|/\s*$)""", RegexOption.IGNORE_CASE),
            reason = "Recursive or forced file deletion can permanently destroy data.",
        ),
        RiskRule(
            id = "pipe_to_shell",
            pattern = Regex("""\b(curl|wget|fetch)\b.*\|\s*(sh|bash|ash|zsh)\b""", RegexOption.IGNORE_CASE),
            reason = "Piping remote content directly into a shell executes untrusted code.",
        ),
        RiskRule(
            id = "filesystem_format_or_raw_write",
            pattern = Regex("""\b(?:mkfs(?:\.\w+)?\b|dd\s+if=|fdisk\b|parted\b|wipefs\b)""", RegexOption.IGNORE_CASE),
            reason = "Low-level disk or block device operations can corrupt storage.",
        ),
        RiskRule(
            id = "device_node_redirection",
            pattern = Regex(""">\s*/dev/(?!null\b)""", RegexOption.IGNORE_CASE),
            reason = "Redirecting output to a raw device node can damage system state.",
        ),
        RiskRule(
            id = "fork_bomb",
            pattern = Regex(""":\(\)\s*\{.*:\|:.*\};:"""),
            reason = "Fork bomb pattern exhausts system processes and freezes the device.",
        ),
        RiskRule(
            id = "privilege_escalation",
            pattern = Regex("""\b(su|sudo|doas)\b""", RegexOption.IGNORE_CASE),
            reason = "Privilege escalation attempts elevated system access.",
        ),
        RiskRule(
            id = "system_power_control",
            pattern = Regex("""\b(reboot|shutdown|poweroff|halt)\b""", RegexOption.IGNORE_CASE),
            reason = "System power commands interrupt device operation.",
        ),
        RiskRule(
            id = "wide_permission_change",
            pattern = Regex("""\bchmod\s+(-[a-zA-Z]*R[a-zA-Z]*\s+)?777\b""", RegexOption.IGNORE_CASE),
            reason = "Granting world-writable permissions weakens sandbox security.",
        ),
        RiskRule(
            id = "kill_init_or_all",
            pattern = Regex("""\bkill\s+-9\s+1\b|\bkillall\s+-9\b""", RegexOption.IGNORE_CASE),
            reason = "Force-terminating critical processes destabilizes the runtime.",
        ),
    )

    private val cautionRules = listOf(
        RiskRule(
            id = "shell_chaining_or_subshell",
            pattern = Regex("""(\|\||&&|;|`|\$\(|\|)"""),
            reason = "Command chaining, pipes, or subshells execute multiple operations.",
        ),
        RiskRule(
            id = "output_redirection",
            pattern = Regex("""(>>|>)"""),
            reason = "Output redirection creates or overwrites files on disk.",
        ),
        RiskRule(
            id = "file_mutation",
            pattern = Regex("""\b(rm|mv|cp|mkdir|rmdir|touch|ln|chmod|chown|truncate|sed\s+-i|tee)\b""", RegexOption.IGNORE_CASE),
            reason = "File system mutation modifies, moves, or deletes files.",
        ),
        RiskRule(
            id = "network_transfer",
            pattern = Regex("""\b(curl|wget|nc|netcat|ssh|scp|sftp|ftp|telnet|ping)\b""", RegexOption.IGNORE_CASE),
            reason = "Network commands transmit or retrieve external data.",
        ),
        RiskRule(
            id = "process_control",
            pattern = Regex("""\b(kill|pkill|killall|nohup)\b""", RegexOption.IGNORE_CASE),
            reason = "Process control commands alter running tasks.",
        ),
        RiskRule(
            id = "android_shell_tools",
            pattern = Regex("""\b(am|pm|settings|service|cmd|dumpsys|setprop|logcat|monkey)\b""", RegexOption.IGNORE_CASE),
            reason = "Android system tools interact with platform services or packages.",
        ),
        RiskRule(
            id = "package_or_vcs_mutation",
            pattern = Regex("""\b(pip|npm|pkg|apt|git\s+(reset|clean|push|checkout|rebase))\b""", RegexOption.IGNORE_CASE),
            reason = "Package or repository commands can alter workspace state.",
        ),
        RiskRule(
            id = "archive_extraction",
            pattern = Regex("""\b(tar|unzip|gzip|gunzip|zip)\b""", RegexOption.IGNORE_CASE),
            reason = "Archive commands write or compress multiple files.",
        ),
    )

    private val safeReadOnlyPrefixes = setOf(
        "ls", "ll", "la", "pwd", "echo", "printf", "cat", "head", "tail",
        "grep", "egrep", "fgrep", "find", "which", "whereis", "whoami", "id",
        "uname", "date", "cal", "uptime", "df", "du", "free", "ps", "wc",
        "sort", "uniq", "diff", "stat", "file", "basename", "dirname",
        "realpath", "readlink", "printenv", "env", "cd", "clear", "history",
        "help", "true", "false", "test", "expr", "seq", "tr", "cut",
    )

    fun classify(command: String, isAiSuggested: Boolean = false): CommandRiskAssessment {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            return CommandRiskAssessment(
                level = CommandRiskLevel.SAFE,
                reason = "Empty command.",
                isAiSuggested = isAiSuggested,
            )
        }

        val dangerousMatches = dangerousRules.filter { it.pattern.containsMatchIn(trimmed) }
        if (dangerousMatches.isNotEmpty()) {
            return CommandRiskAssessment(
                level = CommandRiskLevel.DANGEROUS,
                reason = dangerousMatches.first().reason,
                matchedRules = dangerousMatches.map { it.id },
                isAiSuggested = isAiSuggested,
            )
        }

        val cautionMatches = cautionRules.filter { it.pattern.containsMatchIn(trimmed) }
        if (cautionMatches.isNotEmpty()) {
            return CommandRiskAssessment(
                level = CommandRiskLevel.CAUTION,
                reason = cautionMatches.first().reason,
                matchedRules = cautionMatches.map { it.id },
                isAiSuggested = isAiSuggested,
            )
        }

        val baseToken = trimmed.split(Regex("""\s+""")).firstOrNull()?.substringAfterLast('/')?.lowercase().orEmpty()
        if (baseToken in safeReadOnlyPrefixes) {
            if (baseToken == "find" && Regex("""-(delete|exec|execdir|ok)\b""").containsMatchIn(trimmed)) {
                return CommandRiskAssessment(
                    level = CommandRiskLevel.CAUTION,
                    reason = "find with -exec or -delete can modify or remove files.",
                    matchedRules = listOf("find_mutating_flag"),
                    isAiSuggested = isAiSuggested,
                )
            }
            return CommandRiskAssessment(
                level = CommandRiskLevel.SAFE,
                reason = if (isAiSuggested) {
                    "AI-suggested command requires explicit confirmation before execution."
                } else {
                    "Read-only or informational command."
                },
                isAiSuggested = isAiSuggested,
            )
        }

        return CommandRiskAssessment(
            level = CommandRiskLevel.CAUTION,
            reason = "Unrecognized or custom command requires confirmation before running.",
            matchedRules = listOf("unclassified_command"),
            isAiSuggested = isAiSuggested,
        )
    }
}
