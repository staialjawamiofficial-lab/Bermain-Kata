package com.example

import com.example.data.wordbank.IndonesianWordBank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun allAdventureLevelTargetsAreFormableFromRack() {
        assertEquals(15, IndonesianWordBank.adventureLevels.size)
        IndonesianWordBank.adventureLevels.forEach { level ->
            assertTrue("Level ${level.number} must have targets", level.targets.isNotEmpty())
            level.targets.forEach { entry ->
                assertTrue(
                    "Word '${entry.word}' cannot be formed from rack ${level.letters} in level ${level.number}",
                    IndonesianWordBank.canFormWord(entry.word, level.letters)
                )
                assertTrue(
                    "Word '${entry.word}' must be in bonusAndValidWords",
                    entry.word in IndonesianWordBank.bonusAndValidWords
                )
            }
        }
    }

    @Test
    fun allKatlaTargetsAreFiveLettersAndValid() {
        assertTrue(IndonesianWordBank.katlaTargets.size >= 40)
        IndonesianWordBank.katlaTargets.forEach { entry ->
            assertEquals("Katla word '${entry.word}' must have length 5", 5, entry.word.length)
            assertTrue(
                "Katla word '${entry.word}' must be uppercase letters",
                entry.word.all { it in 'A'..'Z' }
            )
            assertTrue(entry.meaning.isNotBlank())
        }
    }

    @Test
    fun allBlitzPuzzlesHaveNonEmptyCluesAndValidWords() {
        assertTrue(IndonesianWordBank.blitzPuzzles.size >= 25)
        IndonesianWordBank.blitzPuzzles.forEach { puzzle ->
            assertTrue(puzzle.word.length in 4..7)
            assertTrue(puzzle.category.isNotBlank())
            assertTrue(puzzle.clue.isNotBlank())
            assertTrue(puzzle.word in IndonesianWordBank.bonusAndValidWords)
        }
    }
}
