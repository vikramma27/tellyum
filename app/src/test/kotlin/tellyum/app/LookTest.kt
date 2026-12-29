package tellyum.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import tellyum.app.ui.*
import tellyum.core.Reminder
import java.time.ZoneId
import java.time.ZonedDateTime

class LookTest {
    private fun contrast(a: Color, b: Color): Double { val x = a.luminance() + .05; val y = b.luminance() + .05; return if (x > y) x / y else y / x }
    @Test fun textCanBeRead() { for ((n, i) in listOf("day" to Day, "night" to Night)) { for ((m, c) in listOf("text" to i.text, "quiet" to i.quiet, "leaf" to i.leaf, "turmeric" to i.turmeric, "chilli" to i.chilli, "lake" to i.lake, "fibre" to i.fibre)) for (g in listOf(i.ground, i.raised)) assertTrue("$n $m ${contrast(c, g)}", contrast(c, g) >= 4.5); assertTrue(contrast(i.onLeaf, i.leaf) >= 4.5) } }
    @Test fun remindersComeOnTheRightDay() { val z = ZoneId.of("Asia/Kolkata"); val tue = ZonedDateTime.of(2026, 12, 29, 9, 0, 0, 0, z); assertEquals(tue.withHour(13).withMinute(15), Reminders.next(Reminder("lunch", 795), tue)); assertEquals(tue.plusDays(1).withHour(8).withMinute(30), Reminders.next(Reminder("breakfast", 510), tue)); assertEquals(7, Reminders.next(Reminder("weight", 420, days = 64), tue)!!.dayOfWeek.value); assertNull(Reminders.next(Reminder("water", 1, days = 0), tue)) }
    @Test fun sentencesAreSpokenOneByOne() { assertEquals(listOf("Logged.", "2 idlis, 1.5 cups of sambar."), tellyum.app.ai.Speaker.sentences("Logged. 2 idlis, 1.5 cups of sambar.")); assertTrue(tellyum.app.ai.Speaker.isTamil("2 இட்லி (78 g)")) }
}
