package com.smartos.launcher.terminal

/** Independent native commands can be added without modifying command parsing. */
class CommandRegistry {
    private val handlers = linkedMapOf<String, (String) -> String>()
    fun register(name: String, handler: (String) -> String): CommandRegistry {
        require(name.matches(Regex("[a-z][a-z0-9_-]*")))
        require(name !in handlers) { "Duplicate command: $name" }
        handlers[name] = handler
        return this
    }
    fun execute(name: String, arguments: String): String? = handlers[name]?.invoke(arguments)
    fun names(): Set<String> = handlers.keys.toSet()
}
