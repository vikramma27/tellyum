package tellyum.app

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import tellyum.core.*
import java.time.ZoneId
import java.time.ZonedDateTime

/** What the messages say: kind, clear, and never what a doctor should say. */
class NudgeWordsTest {
    @After fun english() { tamil = false }
    private val now = ZonedDateTime.of(2026, 12, 30, 9, 0, 0, 0, ZoneId.of("Asia/Kolkata")); private val day = now.toLocalDate().toEpochDay().toInt(); private val foods = Foods(emptyList())
    private fun due(name: String, m: MealType, before: Boolean = false, missed: Int = 0, told: Boolean = false) = Due(name, Pill(name, "", listOf(PillTime(m, before))), PillTime(m, before), day, missed, told)
    private fun say(vararg p: Part, names: Boolean = true) = NudgeWords.of(Nudge("t", listOf("k"), p.toList()), World(now), foods, emptyList(), names)

    @Test fun oneTablet() { val (a, b) = say(Part.Take(listOf(due("BP tablet", MealType.BREAKFAST)), false)); assertEquals("After breakfast: BP tablet", a); assertTrue(b.isNotBlank()) }
    @Test fun namesStayHidden() { val (a, b) = say(Part.Take(listOf(due("BP tablet", MealType.BREAKFAST)), false), names = false); assertFalse("BP" in a + b); assertTrue("breakfast tablet" in a) }
    @Test fun theThirdDayIsFirmAndCaring() { val (_, b) = say(Part.Take(listOf(due("BP tablet", MealType.BREAKFAST, missed = 2, told = true)), false)); assertTrue(b, "You missed your breakfast tablet two days in a row" in b)
        // Without an answer nobody knows, so it is not called missed.
        val (_, c) = say(Part.Take(listOf(due("BP tablet", MealType.BREAKFAST, missed = 2)), false)); assertFalse(c, "missed" in c); assertTrue(c, "no tick" in c) }
    @Test fun leavingHome() { val (a, b) = say(Part.Leave(day, 560, listOf(due("Iron tablet", MealType.LUNCH)), emptyList()), Part.Take(listOf(due("BP tablet", MealType.BREAKFAST)), false), names = false); assertEquals("Before you go: breakfast tablet", a); assertEquals("You are about to leave in 20 minutes.\nDon't forget your breakfast tablet, and take the lunch tablet with you.", b) }
    @Test fun neverAdvice() { for (ta in listOf(false, true)) { tamil = ta; for (n in listOf(0, 2, 3, 5, 14)) for (t in listOf(true, false)) for (again in listOf(true, false)) { val (a, b) = say(Part.Take(listOf(due("BP tablet", MealType.DINNER, missed = n, told = t)), again)); for (x in listOf("double", "two tablets", "extra", "make up for", "இரண்டு மாத்திரை")) assertFalse("$a $b", x in "$a $b".lowercase()) } } }
}
