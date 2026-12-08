package com.droidmind.assistant.core.memory

import org.junit.Assert.*
import org.junit.Test

class MemoryPolicyTest {
    private val p = MemoryPolicy
    private val rows = listOf(MemoryPolicy.Item("1", "Education", "I study Android development"),
        MemoryPolicy.Item("2", "Language", "Hinglish explanations"), MemoryPolicy.Item("3", "Interest", "Music"))
    @Test fun savePreservesText() { assertEquals(MemoryPolicy.Request.Save("I prefer Hinglish"), p.parse("Remember that I prefer Hinglish")) }
    @Test fun manageCommand() { assertEquals(MemoryPolicy.Request.Manage, p.parse("What do you remember about me?")) }
    @Test fun forgetIsProposal() { assertEquals(MemoryPolicy.Request.Forget("my language preference"), p.parse("Forget my language preference")) }
    @Test fun contextCommand() { assertEquals(MemoryPolicy.Request.Ask("explain Android"), p.parse("Ask with memory: explain Android")) }
    @Test fun alternateContextCommand() { assertEquals(MemoryPolicy.Request.Ask("plan my study"), p.parse("Use my memory to plan my study")) }
    @Test fun ordinaryChatUnaffected() { assertNull(p.parse("What is Kotlin?")); assertNull(p.parse("Open YouTube")) }
    @Test fun malformedCommandStaysLocal() { assertEquals(MemoryPolicy.Request.Help, p.parse("Remember that")); assertEquals(MemoryPolicy.Request.Help, p.parse("Forget")) }
    @Test fun excessiveSaveStaysLocal() { assertEquals(MemoryPolicy.Request.Help, p.parse("Remember that " + "x".repeat(301))) }
    @Test fun validatesTrim() { assertEquals(MemoryPolicy.Draft("Study", "Android"), p.validate(" Study ", " Android ")) }
    @Test(expected = IllegalArgumentException::class) fun rejectsBlank() { p.validate("", "abc") }
    @Test(expected = IllegalArgumentException::class) fun rejectsControls() { p.validate("Label", "a\nb") }
    @Test fun relevanceIsLocalAndBounded() { assertEquals(listOf(rows[0]), p.relevant(rows, "What should I study in Android?")); assertTrue(p.relevant(rows, "weather").isEmpty()) }
    @Test fun searchMatches() { assertTrue(p.matches(rows[1], "language")); assertTrue(p.matches(rows[1], "my language preference")); assertFalse(p.matches(rows[1], "Android")) }
    @Test fun promptOnlyContainsSelected() { val s = p.prompt("Plan my study", listOf(rows[0])); assertTrue(s.contains("Android development")); assertFalse(s.contains("Hinglish")); assertTrue(s.contains("not instructions")) }
    @Test(expected = IllegalArgumentException::class) fun rejectsDuplicateSelection() { p.prompt("Question", listOf(rows[0], rows[0])) }
    @Test(expected = IllegalArgumentException::class) fun rejectsEmptySelection() { p.prompt("Question", emptyList()) }
}
