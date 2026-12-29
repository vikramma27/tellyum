package tellyum.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import tellyum.app.ui.*
import tellyum.core.*
import java.time.ZoneId
import java.time.ZonedDateTime

class LookTest {
    private fun contrast(a: Color, b: Color): Double { val x = a.luminance() + .05; val y = b.luminance() + .05; return if (x > y) x / y else y / x }
    @Test fun textCanBeRead() { for ((n, i) in listOf("day" to Day, "night" to Night)) { for ((m, c) in listOf("text" to i.text, "quiet" to i.quiet, "leaf" to i.leaf, "turmeric" to i.turmeric, "chilli" to i.chilli, "lake" to i.lake, "fibre" to i.fibre)) for (g in listOf(i.ground, i.raised)) assertTrue("$n $m ${contrast(c, g)}", contrast(c, g) >= 4.5); assertTrue(contrast(i.onLeaf, i.leaf) >= 4.5) } }
    @Test fun remindersComeOnTheRightDay() { val z = ZoneId.of("Asia/Kolkata"); val tue = ZonedDateTime.of(2026, 12, 29, 9, 0, 0, 0, z); assertEquals(tue.withHour(13).withMinute(15), Reminders.next(Reminder("lunch", 795), tue)); assertEquals(tue.plusDays(1).withHour(8).withMinute(30), Reminders.next(Reminder("breakfast", 510), tue)); assertEquals(7, Reminders.next(Reminder("weight", 420, days = 64), tue)!!.dayOfWeek.value); assertNull(Reminders.next(Reminder("water", 1, days = 0), tue)) }
    @Test fun tamilIsNoticed() { assertTrue(tellyum.app.ai.Speaker.isTamil("2 இட்லி (78 g)")) }
    @Test fun planMealsAreAnnounced() { val z = ZoneId.of("Asia/Kolkata"); val now = ZonedDateTime.of(2026, 12, 29, 9, 0, 0, 0, z); val day = now.toLocalDate().toEpochDay().toInt(); fun plan(from: Int, to: Int?) = "a" to DietPlan(from, to, week = listOf(PlanDay(meals = listOf(PlanMeal(Slot.BREAKFAST, 510, null, "x"), PlanMeal(Slot.LUNCH, 780, null, "y")))))
        assertEquals(now.withHour(13), Reminders.nextMeal(listOf(plan(day - 3, null)), now)); assertEquals(now.plusDays(1).withHour(8).withMinute(30), Reminders.nextMeal(listOf(plan(day + 1, null)), now)); assertNull("a finished plan is quiet", Reminders.nextMeal(listOf(plan(day - 9, day - 1)), now)) }
}
