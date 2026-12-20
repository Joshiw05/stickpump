package de.gymtracker.core.glossary

import kotlin.test.Test
import kotlin.test.assertTrue

class GlossaryTest {
    @Test fun textsStayShort() {
        GlossaryTerm.entries.forEach { g ->
            val sentences = g.term.text.replace("z. B.", "zB").split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
            assertTrue(sentences.size <= 2, "${g.name}: ${sentences.size} Sätze")
            assertTrue(g.term.text.length <= 200, "${g.name}: ${g.term.text.length} Zeichen")
            assertTrue(g.term.title.isNotBlank())
        }
    }
}
