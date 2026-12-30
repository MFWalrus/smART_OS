package com.smartos.launcher.terminal

import org.junit.Assert.*
import org.junit.Test

class TerminalCoreTest {
    @Test fun registryRoutesAndRejectsDuplicates() {
        val registry = CommandRegistry().register("ping") { "pong $it" }
        assertEquals("pong now", registry.execute("ping", "now"))
        assertNull(registry.execute("unknown", ""))
        try { registry.register("ping") { "again" }; fail("Expected duplicate rejection") } catch (_: IllegalArgumentException) { }
    }
    @Test fun aliasesExpandOnlyOnceAndKeepArguments() {
        assertEquals("launch firefox", TerminalCore.expand("ff firefox", mapOf("ff" to "launch")))
        assertEquals("b", TerminalCore.expand("a", mapOf("a" to "b", "b" to "a")))
        assertFalse(TerminalCore.validAlias("linux", "help"))
    }
    @Test fun suggestionsUseCommandsAliasesAndApps() {
        assertTrue("launch Firefox" in TerminalCore.suggestions("launch Fir", emptyMap(), listOf("Firefox", "Camera")))
        assertTrue("linux git status" in TerminalCore.suggestions("linux git s", emptyMap(), emptyList()))
        assertTrue("fire" in TerminalCore.suggestions("fi", mapOf("fire" to "launch Firefox"), emptyList()))
    }
    @Test fun linuxDoesNotAcceptShellSyntaxOrPathsAsExecutable() {
        assertEquals(listOf("python", "--version"), TerminalCore.linuxArguments("python --version"))
        assertNull(TerminalCore.linuxArguments("rm -rf /; echo done"))
        assertNull(TerminalCore.linuxArguments("/system/bin/sh"))
        assertNull(TerminalCore.linuxArguments("echo $(id)"))
        assertEquals(listOf("python", "my script.py"), TerminalCore.linuxArguments("python \"my script.py\""))
        assertNull(TerminalCore.linuxArguments("echo 'unfinished"))
        assertTrue(TerminalCore.validWorkingDirectory("~/Projects/Rambouse"))
        assertFalse(TerminalCore.validWorkingDirectory("~/../etc"))
    }
}
