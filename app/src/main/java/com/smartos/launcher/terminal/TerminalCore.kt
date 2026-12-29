package com.smartos.launcher.terminal

/** Pure, deterministic terminal parsing. Aliases expand once, never recursively. */
object TerminalCore {
    val commands = listOf("help", "clear", "reset", "dashboard", "theme", "mode", "files", "ls", "cd", "open", "project", "projects", "spaces", "ai", "weather", "remote", "apps", "launch", "search", "battery", "storage", "memory", "system", "termux", "linux", "settings", "home", "history", "alias", "unalias")
    fun expand(line: String, aliases: Map<String, String>): String {
        val trimmed = line.trim()
        val key = trimmed.substringBefore(' ').lowercase()
        val replacement = aliases[key] ?: return trimmed
        return replacement + trimmed.substring(key.length)
    }
    fun validAlias(name: String, value: String): Boolean =
        name.matches(Regex("[a-z][a-z0-9_-]{0,31}")) && name !in commands && value.isNotBlank() && value.length <= 256 && !value.contains('\n')
    fun suggestions(input: String, aliases: Map<String, String>, apps: List<String>): List<String> {
        val q = input.trimStart()
        if (q.startsWith("linux ", true)) {
            val rest = q.substringAfter(' ')
            val suggestions = listOf("pwd", "ls", "python", "git", "git status", "python --version")
            return suggestions.filter { it.startsWith(rest, true) && !it.equals(rest, true) }.take(5).map { "linux $it" }
        }
        if (q.startsWith("launch ", true)) {
            val prefix = q.substringAfter(' ')
            return apps.filter { it.startsWith(prefix, true) }.take(5).map { "launch $it" }
        }
        if (' ' in q || q.isEmpty()) return emptyList()
        return (commands + aliases.keys).distinct().sorted().filter { it.startsWith(q, true) && !it.equals(q, true) }.take(5)
    }
    /** Parse arguments without ever invoking a shell or expanding variables. */
    fun linuxArguments(input: String): List<String>? {
        val text = input.trim()
        if (text.isEmpty() || text.length > 512 || text.any { it == '\n' || it == '\r' || it == '\u0000' }) return null
        val words = mutableListOf<String>()
        val current = StringBuilder()
        var quote: Char? = null
        var escaped = false
        var started = false
        for (c in text) {
            when {
                escaped -> { current.append(c); escaped = false; started = true }
                c == '\\' && quote != '\'' -> { escaped = true; started = true }
                quote != null && c == quote -> { quote = null; started = true }
                quote != null -> { current.append(c); started = true }
                c == '\'' || c == '"' -> { quote = c; started = true }
                c.isWhitespace() -> { if (started) { words.add(current.toString()); current.clear(); started = false } }
                c in ";|&<>$`(){}" -> return null
                else -> { current.append(c); started = true }
            }
        }
        if (quote != null || escaped) return null
        if (started) words.add(current.toString())
        if (words.isEmpty() || !words.first().matches(Regex("[A-Za-z0-9_.+-]+")) || words.first() == "." || words.first() == "..") return null
        return words
    }
    fun validWorkingDirectory(path: String): Boolean = path == "~" || (path.startsWith("~/") && path.length <= 240 && path.substring(2).split('/').all { it.isNotBlank() && it != "." && it != ".." && it.matches(Regex("[A-Za-z0-9_. -]+")) })
}
