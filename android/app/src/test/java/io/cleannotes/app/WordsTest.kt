package io.cleannotes.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class WordsTest {
    private val list = File("../../shared/words.txt").readLines()
    private val zeros = "abandon ".repeat(23) + "art"
    private val ones = "zoo ".repeat(23) + "vote"

    @Test fun usesTheWholeBip39List() {
        assertEquals(2048, list.size)
        assertEquals(2048, list.map { it.take(4) }.toSet().size)
    }

    @Test fun turnsKeyBytesIntoTheStandardWords() {
        assertEquals(zeros, Words.of(ByteArray(32)))
        assertEquals(ones, Words.of(ByteArray(32) { -1 }))
    }

    @Test fun acceptsAPastedNumberedListInCapitals() {
        val numbered = zeros.split(" ").mapIndexed { i, w -> "${i + 1} ${w.uppercase()}" }.joinToString("\n")
        assertEquals(zeros, Words.parse(numbered))
    }

    @Test fun refusesAWrongChecksumAnUnknownWordAndAWrongCount() {
        assertNull(Words.parse(zeros.replace("art", "zoo")))
        assertNull(Words.parse(zeros.replace("art", "sheaf")))
        assertNull(Words.parse("abandon ".repeat(12)))
        assertNull(Words.parse(""))
    }

    @Test fun makesNewWordsThatReadBack() {
        val made = Words.new()
        assertEquals(made, Words.parse(made))
        assertNotEquals(made, Words.new())
    }
}
